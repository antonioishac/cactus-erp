package br.com.cactusdigital.erp.fiscal.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Venda, estoque e títulos tocados pela NF-e autorizada/cancelada. Todas as escritas são idempotentes no destino. */
@Service
@RequiredArgsConstructor
public class IntegracaoVendaClient {

    private final RestClient vendasRestClient;
    private final RestClient estoqueRestClient;
    private final RestClient financeiroRestClient;

    public record Item(Long produtoId, Long depositoId, BigDecimal valorUnitario) {
    }

    public record Venda(Long empresaId, Long clienteId, String situacao, List<Item> itens) {
    }

    public Venda buscarVenda(Long vendaId) {
        return vendasRestClient.get().uri("/api/v1/vendas/{id}", vendaId).retrieve().body(Venda.class);
    }

    /** Só o aviso: a venda continua como está; cancelar ou reemitir é decisão do usuário. */
    public void avisarNfeCancelada(Long vendaId, Long numero, Instant canceladaEm) {
        vendasRestClient.put().uri("/api/v1/vendas/{id}/nfe-cancelada", vendaId)
                .body(Map.of("numero", numero, "canceladaEm", canceladaEm))
                .retrieve().toBodilessEntity();
    }

    public void limparNfeCancelada(Long vendaId) {
        vendasRestClient.delete().uri("/api/v1/vendas/{id}/nfe-cancelada", vendaId)
                .retrieve().toBodilessEntity();
    }

    /** {@code devolucaoItemId} é a chave de idempotência no estoque. */
    public void entradaDevolucao(Long devolucaoItemId, Long produtoId, Long depositoId, BigDecimal quantidade, String observacao) {
        estoqueRestClient.post().uri("/api/v1/movimentos")
                .body(Map.of("produtoId", produtoId, "depositoId", depositoId, "tipoMovimento", "ENTRADA",
                        "quantidade", quantidade, "origemTipo", "DEVOLUCAO_NFE", "origemId", devolucaoItemId,
                        "observacao", observacao))
                .retrieve().toBodilessEntity();
    }

    public void lancarIcmsSt(Long vendaId, Long empresaId, Long clienteId, BigDecimal valor) {
        financeiroRestClient.post().uri("/api/v1/contas-receber/de-venda/{id}/icms-st", vendaId)
                .body(Map.of("empresaId", empresaId, "clienteId", clienteId, "valor", valor))
                .retrieve().toBodilessEntity();
    }

    public void cancelarIcmsSt(Long vendaId) {
        financeiroRestClient.post().uri("/api/v1/contas-receber/de-venda/{id}/icms-st/cancelar", vendaId)
                .retrieve().toBodilessEntity();
    }

    /** Os títulos da venda passam a somar {@code novoValor} (nunca aumenta). */
    public void ajustarValorVenda(Long vendaId, BigDecimal novoValor) {
        financeiroRestClient.post().uri("/api/v1/contas-receber/de-venda/{id}/ajustar-valor", vendaId)
                .body(Map.of("valor", novoValor))
                .retrieve().toBodilessEntity();
    }
}
