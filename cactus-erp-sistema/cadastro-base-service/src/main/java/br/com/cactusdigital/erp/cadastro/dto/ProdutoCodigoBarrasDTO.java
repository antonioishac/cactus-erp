package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProdutoCodigoBarrasDTO(
        @NotNull @Pattern(regexp = "\\d{6,14}", message = "Código de barras deve ter de 6 a 14 dígitos") String codigo,
        @NotNull @DecimalMin("0.000001") @Digits(integer = 12, fraction = 6) BigDecimal fator,
        @Size(max = 60) String descricao) {
}
