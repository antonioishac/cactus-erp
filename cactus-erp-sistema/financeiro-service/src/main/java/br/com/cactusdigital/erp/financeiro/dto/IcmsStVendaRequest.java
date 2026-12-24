package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record IcmsStVendaRequest(@NotNull Long empresaId, @NotNull Long clienteId, @NotNull @Positive BigDecimal valor) {
}
