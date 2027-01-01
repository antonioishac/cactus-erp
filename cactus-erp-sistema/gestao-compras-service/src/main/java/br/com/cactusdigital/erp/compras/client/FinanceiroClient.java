package br.com.cactusdigital.erp.compras.client;

import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Chama {@code POST /api/v1/contas-pagar/gerar-de-compra} no {@code financeiro-service}
 * quando um {@code PedidoCompra} vira {@code RECEBIDO_TOTAL} — fecha o gap registrado
 * desde a Fase 7/financeiro-service ("{@code ContaPagar} só {@code MANUAL}"). Idempotente
 * do lado do {@code financeiro-service} (rejeita 409 se o pedido já gerou contas) — aqui
 * só repassa a chamada, não trata o 409 como sucesso silencioso.
 * <p>
 * <b>Compensação real via saga (ver {@code RecebimentoCompraService#registrar})</b> — ver
 * Javadoc de {@link EstoqueClient} e de {@code vendas-service.FinanceiroClient} (mesmo
 * espírito exato do lado de venda): {@link #estornarContasDeCompra} existe por
 * simetria/futuro-proofing — é o ÚLTIMO passo da saga hoje, então nada vem depois pra
 * falhar e acionar a compensação dele nesta pilot.
 */
@Service
@RequiredArgsConstructor
public class FinanceiroClient {

    private final RestClient financeiroRestClient;

    public void gerarContasPagar(GerarContasPagarClientRequest request) {
        try {
            financeiroRestClient.post()
                    .uri("/api/v1/contas-pagar/gerar-de-compra")
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw FalhaRemota.de(ex, ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "Contas a pagar não geradas");
        }
    }

    /** Compensação de {@link #gerarContasPagar} — cancela todas as {@code ContaPagar} geradas pra este pedido de compra (best-effort, chamado só pela saga quando um passo POSTERIOR falhar depois deste ter tido sucesso). */
    public void estornarContasDeCompra(Long pedidoCompraId) {
        try {
            financeiroRestClient.post()
                    .uri("/api/v1/contas-pagar/de-compra/{pedidoCompraId}/estornar", pedidoCompraId)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            throw FalhaRemota.de(ex, ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "Contas a pagar não estornadas");
        }
    }

    private record Abatimento(java.math.BigDecimal valorAbatido) {
    }

    /** Idempotente por devolução; devolve quanto coube nos títulos em aberto. */
    public java.math.BigDecimal abaterDevolucao(AbaterDevolucaoClientRequest request) {
        try {
            return financeiroRestClient.post().uri("/api/v1/contas-pagar/abater-devolucao").body(request)
                    .retrieve().body(Abatimento.class).valorAbatido();
        } catch (RestClientException ex) {
            throw FalhaRemota.de(ex, ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "Devolução não abatida no contas a pagar");
        }
    }

    private record Baixa(Long id, String observacao, boolean estornado) {
    }

    private record Titulo(Long id, java.util.List<Baixa> baixas) {
    }

    /** Estorna as baixas por desconto que a devolução fez. Repetir não estorna de novo. */
    public void estornarAbatimentoDevolucao(Long pedidoCompraId, java.util.List<Long> importacaoIds, Long devolucaoId,
            String motivo) {
        String marca = "Devolução ao fornecedor #" + devolucaoId;
        try {
            var titulos = financeiroRestClient.get()
                    .uri(u -> u.path("/api/v1/contas-pagar/de-pedido/{id}")
                            .queryParam("importacaoIds", importacaoIds.toArray()).build(pedidoCompraId))
                    .retrieve().body(new org.springframework.core.ParameterizedTypeReference<java.util.List<Titulo>>() { });
            for (Titulo titulo : titulos) {
                for (Baixa baixa : titulo.baixas()) {
                    if (!baixa.estornado() && marca.equals(baixa.observacao())) {
                        financeiroRestClient.post().uri("/api/v1/contas-pagar/{id}/baixas/{baixaId}/estornar",
                                titulo.id(), baixa.id()).body(java.util.Map.of("motivo", motivo)).retrieve().toBodilessEntity();
                    }
                }
            }
        } catch (RestClientException ex) {
            throw FalhaRemota.de(ex, ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "Abatimento da devolução não estornado");
        }
    }

    public void gerarContasPagarDeNfe(GerarContasPagarNfeClientRequest request) {
        try {
            financeiroRestClient.post().uri("/api/v1/contas-pagar/gerar-de-nfe").body(request)
                    .retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            throw FalhaRemota.de(ex, ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "Contas a pagar não geradas");
        }
    }

    /** Recusado (409) pelo financeiro se alguma parcela já foi paga. */
    public void estornarContasDeNfe(Long importacaoId) {
        try {
            financeiroRestClient.post().uri("/api/v1/contas-pagar/de-nfe/{id}/estornar", importacaoId)
                    .retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            throw FalhaRemota.de(ex, ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "Contas a pagar não estornadas");
        }
    }
}
