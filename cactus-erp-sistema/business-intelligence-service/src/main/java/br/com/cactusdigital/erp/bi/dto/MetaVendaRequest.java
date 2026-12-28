package br.com.cactusdigital.erp.bi.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;

/** {@code mes}: qualquer dia do mês da meta. */
public record MetaVendaRequest(
        @NotNull Long empresaId,
        @NotNull LocalDate mes,
        @NotNull @Positive @Digits(integer = 12, fraction = 6) BigDecimal valor) {
}
