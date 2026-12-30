package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Previsão de ruptura considerando o que já está a caminho. */
public record RupturaRequest(
        @NotNull Long empresaId,
        @Min(14) @Max(365) Integer diasHistorico,
        @NotNull @Size(max = 5000) List<@Valid @NotNull ACaminho> aCaminho) {

    public record ACaminho(@NotNull Long produtoId, @NotNull @Positive BigDecimal quantidade, LocalDate previsao) {
    }
}
