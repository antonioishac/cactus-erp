package br.com.cactusdigital.erp.agentes.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Preço em R$ por milhão de tokens. */
public record PrecoModeloRequest(
        @NotBlank @Size(max = 100) String modelo,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal precoEntradaMilhao,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal precoSaidaMilhao) {
}
