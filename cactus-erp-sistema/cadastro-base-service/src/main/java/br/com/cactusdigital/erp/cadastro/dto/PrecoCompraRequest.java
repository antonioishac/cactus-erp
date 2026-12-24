package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Último preço de compra (sem despesas) e custo de entrada, por unidade de estoque. */
public record PrecoCompraRequest(
        @NotNull @DecimalMin("0") BigDecimal valorCompra,
        @NotNull @DecimalMin("0") BigDecimal valorCusto) {
}
