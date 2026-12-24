package br.com.cactusdigital.erp.compras.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** {@code fatorConversao}: quantas unidades de estoque há em 1 unidade da nota (ex.: CX com 12 = 12). */
public record VincularItemNfeRequest(
        @NotNull Long produtoId,
        @NotNull @DecimalMin("0.000001") @Digits(integer = 9, fraction = 6) BigDecimal fatorConversao) {
}
