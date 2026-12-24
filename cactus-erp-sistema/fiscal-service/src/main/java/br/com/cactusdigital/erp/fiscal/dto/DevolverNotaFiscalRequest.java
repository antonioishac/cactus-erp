package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

/** Itens a devolver; corpo ausente ou lista vazia devolve todo o saldo da NF-e. */
public record DevolverNotaFiscalRequest(List<@Valid Item> itens) {

    public record Item(@NotNull Integer numeroItem, @NotNull @Positive BigDecimal quantidade) {
    }
}
