package br.com.cactusdigital.erp.loja.entity;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ItemCombo(@NotNull Long varianteId, @Min(1) int quantidade) {
}
