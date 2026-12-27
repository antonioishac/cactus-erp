package br.com.cactusdigital.erp.vendas.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.List;

/** Quantidades são o total conferido do item, não o incremento: reenviar não soma em dobro. */
public record ConferenciaRequest(@NotNull List<@Valid Item> itens, boolean concluir) {

    public record Item(@NotNull Long itemId, @NotNull @PositiveOrZero BigDecimal quantidade) {
    }
}
