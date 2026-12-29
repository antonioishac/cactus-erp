package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import java.math.BigDecimal;
import java.util.List;

public record SituacaoErpResponse(
        Long depositoErpId, Long clienteErpId, int variantesVinculadas, long lancamentosPendentes, List<Pendencia> pendencias,
        VinculoVendaRequest venda) {

    public record Pendencia(
            /** SAIDA | ENTRADA (quantidade) ou TITULO | CANCELAMENTO_TITULO (valor) */
            Long pedidoId, String tipo, BigDecimal quantidade, SituacaoIntegracao situacao,
            int tentativas, String ultimoErro) {
    }
}
