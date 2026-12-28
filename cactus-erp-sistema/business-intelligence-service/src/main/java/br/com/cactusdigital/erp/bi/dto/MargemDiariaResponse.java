package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Margem bruta do dia. {@code valorCusteado} é a parte de {@code valor} com custo conhecido; a margem vale sobre ela. */
public record MargemDiariaResponse(LocalDate data, BigDecimal valor, BigDecimal valorCusteado, BigDecimal custo,
                                   BigDecimal margem, BigDecimal margemPercentual) {
}
