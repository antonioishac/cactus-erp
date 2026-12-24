package br.com.cactusdigital.erp.producao.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record FichaItemRequest(
        @NotNull Long produtoId,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6) BigDecimal quantidade,
        @Size(max = 10) String unidade,
        @DecimalMin(value = "0", inclusive = false) @Digits(integer = 9, fraction = 9) BigDecimal fatorConversao,
        @DecimalMin("0") @DecimalMax(value = "100", inclusive = false) @Digits(integer = 3, fraction = 4) BigDecimal perdaPercentual) {
}
