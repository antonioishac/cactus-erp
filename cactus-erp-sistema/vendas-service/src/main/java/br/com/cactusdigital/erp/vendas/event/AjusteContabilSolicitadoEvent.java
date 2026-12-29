package br.com.cactusdigital.erp.vendas.event;

import java.math.BigDecimal;

/** O evento contabilizado passou a valer menos (devolução parcial). */
public record AjusteContabilSolicitadoEvent(Long empresaId, String evento, Long origemId, BigDecimal valorFinal, String motivo) {
}
