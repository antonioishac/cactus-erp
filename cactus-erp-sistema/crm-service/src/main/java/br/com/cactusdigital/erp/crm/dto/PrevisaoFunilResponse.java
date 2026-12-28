package br.com.cactusdigital.erp.crm.dto;

import java.math.BigDecimal;

/** {@code mes} no formato yyyy-MM; nulo agrupa as oportunidades sem previsão de fechamento. */
public record PrevisaoFunilResponse(String mes, long quantidade, long semProbabilidade, BigDecimal valorTotal, BigDecimal valorPonderado) {
}
