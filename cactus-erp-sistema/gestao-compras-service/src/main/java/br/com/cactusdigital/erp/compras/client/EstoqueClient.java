package br.com.cactusdigital.erp.compras.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Chamada síncrona serviço-a-serviço do {@code gestao-compras-service} pro
 * {@code controle-estoque-service} — confirma recebimento de compra gerando
 * {@code ENTRADA}, uma chamada por item.
 * <p>
 * <b>Superada pela saga orquestrada (ver {@code RecebimentoCompraService#registrar}/
 * {@code br.com.cactusdigital.erp.common.saga.SagaOrchestrator})</b>: a limitação
 * originalmente registrada aqui ("sem saga/compensação — item 1..K-1 já debitados não são
 * revertidos") passou a ter uma compensação real — {@link #registrarSaida} é chamado
 * pela saga em ordem reversa se um passo POSTERIOR falhar, gerando uma {@code SAIDA}
 * real ({@code origemTipo=ESTORNO_COMPRA}) que desfaz a {@code ENTRADA} do mesmo item.
 * Mesmo espírito, mesmo padrão, de {@code vendas-service.EstoqueClient}. Continua valendo
 * o mesmo aviso já registrado no Javadoc de {@code SagaOrchestrator}: isto não é rollback
 * de banco, é uma nova operação de negócio compensatória — nem {@link #registrarEntrada}
 * nem {@link #registrarSaida} são idempotentes por si só.
 */
@Service
@RequiredArgsConstructor
public class EstoqueClient {

    private final RestClient estoqueRestClient;

    public void registrarEntrada(EstoqueMovimentoClientRequest request) {
        postMovimento(request, "Falha ao registrar entrada de estoque no controle-estoque-service: ");
    }

    /** Compensação de {@link #registrarEntrada} — gera {@code SAIDA} real (ledger append-only, nunca apaga o movimento original), usado só pela saga em {@code RecebimentoCompraService#registrar}. */
    public void registrarSaida(EstoqueMovimentoClientRequest request) {
        postMovimento(request, "Falha ao registrar saída de estoque (compensação) no controle-estoque-service: ");
    }

    public record Deposito(Long id, Long empresaId) {
    }

    public record Lote(Long id, String codigo) {
    }

    private record Lotes(java.util.List<Lote> conteudo) {
    }

    private record NovoLote(Long produtoId, String codigo, java.time.LocalDate dataFabricacao,
            java.time.LocalDate dataValidade, String situacao) {
    }

    public Deposito buscarDeposito(Long id) {
        try {
            return estoqueRestClient.get().uri("/api/v1/depositos/{id}", id).retrieve().body(Deposito.class);
        } catch (HttpClientErrorException.NotFound ex) {
            return null; // inexistente é erro do pedido, não da integração
        } catch (RestClientException ex) {
            throw new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_ESTOQUE,
                    "Falha ao consultar o depósito: " + ex.getMessage());
        }
    }

    /** Id do lote do produto com esse código, criando-o se não existir. */
    public Long obterOuCriarLote(Long produtoId, String codigo, java.time.LocalDate fabricacao,
            java.time.LocalDate validade) {
        try {
            Lotes existentes = estoqueRestClient.get()
                    .uri("/api/v1/lotes?produtoId={produtoId}&size=2000", produtoId)
                    .retrieve().body(Lotes.class);
            return existentes.conteudo().stream().filter(l -> l.codigo().equalsIgnoreCase(codigo)).map(Lote::id)
                    .findFirst()
                    .orElseGet(() -> estoqueRestClient.post().uri("/api/v1/lotes")
                            .body(new NovoLote(produtoId, codigo, fabricacao, validade, "ATIVO"))
                            .retrieve().body(Lote.class).id());
        } catch (RestClientException ex) {
            throw new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_ESTOQUE,
                    "Falha ao registrar o lote " + codigo + ": " + ex.getMessage());
        }
    }

    private void postMovimento(EstoqueMovimentoClientRequest request, String mensagemErro) {
        try {
            estoqueRestClient.post()
                    .uri("/api/v1/movimentos")
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_ESTOQUE, mensagemErro + ex.getMessage());
        }
    }
}
