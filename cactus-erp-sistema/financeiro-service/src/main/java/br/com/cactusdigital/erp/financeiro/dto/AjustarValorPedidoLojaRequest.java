package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record AjustarValorPedidoLojaRequest(@NotNull @DecimalMin("0.00") BigDecimal valor) {
}
