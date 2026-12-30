package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.LocalDate;

public record TaxaEntregadorRequest(@NotNull Long pedidoId, @NotNull Long empresaId, @NotNull Long contaBancariaId,
        @NotNull @Positive BigDecimal valor, LocalDate dataPagamento) {
}
