package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.MotivoBloqueio;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record BloqueioRequest(
        @NotNull Long produtoId,
        @NotNull Long depositoId,
        @NotNull MotivoBloqueio motivo,
        @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
        @Size(max = 200) String observacao) {
}
