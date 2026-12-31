package br.com.cactusdigital.erp.os.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.os.exception.OsErrorCode;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Baixa e devolução das peças da OS no {@code controle-estoque-service}; idempotentes por {@code origemId}. */
@Service
@RequiredArgsConstructor
public class EstoqueClient {

    private final RestClient estoqueRestClient;

    private record Movimento(Long produtoId, Long depositoId, String tipoMovimento, BigDecimal quantidade,
            String origemTipo, Long origemId, String observacao, String chaveIdempotencia, String chaveDesfeita,
            Boolean somenteSeAplicada) {
    }

    private record DepositoDaEmpresa(Long empresaId) {
    }

    public Long empresaDoDeposito(Long depositoId) {
        try {
            return estoqueRestClient.get().uri("/api/v1/depositos/{id}", depositoId)
                    .retrieve().body(DepositoDaEmpresa.class).empresaId();
        } catch (HttpClientErrorException.NotFound ex) {
            throw new BusinessException(OsErrorCode.DEPOSITO_DE_OUTRA_EMPRESA, "Depósito não encontrado");
        } catch (RestClientException ex) {
            throw new BusinessException(OsErrorCode.FALHA_INTEGRACAO_ESTOQUE,
                    "Não foi possível conferir o depósito no estoque: " + ex.getMessage());
        }
    }

    public void baixar(Long produtoId, Long depositoId, BigDecimal quantidade, Long baixaId, Long osId) {
        postar(new Movimento(produtoId, depositoId, "SAIDA", quantidade, "ORDEM_SERVICO", baixaId, "OS #" + osId,
                "OS-BAIXA:" + baixaId, null, null));
    }

    /**
     * Volta pelo custo médio (sem informar custo).
     *
     * @param somenteSeBaixada o resultado da baixa é desconhecido (falha no meio): só devolve o que de fato saiu.
     */
    public void devolver(Long produtoId, Long depositoId, BigDecimal quantidade, Long baixaId, Long osId,
            boolean somenteSeBaixada) {
        postar(new Movimento(produtoId, depositoId, "ENTRADA", quantidade, "ESTORNO_ORDEM_SERVICO", baixaId,
                "Estorno da OS #" + osId, "OS-DEVOLUCAO:" + baixaId, "OS-BAIXA:" + baixaId, somenteSeBaixada));
    }

    private void postar(Movimento movimento) {
        try {
            estoqueRestClient.post().uri("/api/v1/movimentos").body(movimento).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.UnprocessableContent ex) {
            ProblemDetail problema = ex.getResponseBodyAs(ProblemDetail.class);
            if (ex.getResponseBodyAsString().contains("ESTOQUE_SALDO_INSUFICIENTE") && problema != null) {
                throw new BusinessException(OsErrorCode.SALDO_INSUFICIENTE,
                        "Produto " + movimento.produtoId() + ": " + problema.getDetail());
            }
            throw falha(ex);
        } catch (RestClientException ex) {
            throw falha(ex);
        }
    }

    private static BusinessException falha(RestClientException ex) {
        return new BusinessException(OsErrorCode.FALHA_INTEGRACAO_ESTOQUE,
                "Falha ao movimentar o estoque da OS: " + ex.getMessage());
    }
}
