package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

public record AjustarValorVendaRequest(@NotNull @PositiveOrZero BigDecimal valor) {
}
