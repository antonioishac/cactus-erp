package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AvaliarRequest(@NotNull Long produtoId, @Min(1) @Max(5) int nota, @Size(max = 500) String comentario) {
}
