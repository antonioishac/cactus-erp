package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record MovimentacaoEnderecoRequest(@NotNull Long produtoId, @NotNull Long origemId, @NotNull Long destinoId,
        @NotNull @Positive BigDecimal quantidade) {
}
