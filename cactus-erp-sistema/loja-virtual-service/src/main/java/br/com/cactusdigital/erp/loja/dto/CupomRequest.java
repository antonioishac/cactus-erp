package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.TipoCupom;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CupomRequest(
        @NotNull Long lojaId,
        @NotBlank @Size(max = 30) @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "deve conter só letras, números, hífen e sublinhado") String codigo,
        @NotNull TipoCupom tipo,
        @NotNull @DecimalMin(value = "0", message = "não pode ser negativo") BigDecimal valor,
        @DecimalMin("0") BigDecimal valorMinimo,
        LocalDate validoAte,
        @Min(1) Integer usosMaximos,
        Boolean automatico,
        Long categoriaLojaId,
        Long produtoLojaId) {
}
