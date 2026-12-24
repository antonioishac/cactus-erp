package br.com.cactusdigital.erp.producao.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** "Se o insumo subir X%": percentual negativo simula queda. */
public record SimulacaoRequest(
        @DecimalMin(value = "0", inclusive = false) BigDecimal quantidade,
        @NotEmpty @Size(max = 100) List<@Valid @NotNull Ajuste> ajustes) {

    public record Ajuste(@NotNull Long produtoId, @NotNull @DecimalMin("-100") BigDecimal percentual) {
    }
}
