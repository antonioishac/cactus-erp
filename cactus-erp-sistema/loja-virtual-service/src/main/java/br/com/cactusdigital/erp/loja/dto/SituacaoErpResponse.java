package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoEstoque;
import java.math.BigDecimal;
import java.util.List;

public record SituacaoErpResponse(
        Long depositoErpId, int variantesVinculadas, long lancamentosPendentes, List<Pendencia> pendencias) {

    public record Pendencia(
            Long pedidoId, TipoIntegracaoEstoque tipo, BigDecimal quantidade, SituacaoIntegracao situacao,
            int tentativas, String ultimoErro) {
    }
}
