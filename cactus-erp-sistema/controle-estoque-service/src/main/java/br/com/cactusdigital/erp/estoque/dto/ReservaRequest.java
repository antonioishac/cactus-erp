package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Estado desejado das reservas de uma origem (substitui o anterior). {@code parcial} reserva o que houver em vez de
 * recusar; {@code expiraEm} nulo não expira.
 */
public record ReservaRequest(@NotNull List<@Valid Item> itens, Instant expiraEm, boolean parcial) {

    public record Item(@NotNull Long produtoId, @NotNull Long depositoId,
            @NotNull @DecimalMin("0.000001") BigDecimal quantidade) {
    }
}
