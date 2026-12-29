package br.com.cactusdigital.erp.vendas.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;

/** O que restou da venda após uma devolução parcial: valores finais, não a diferença. */
public record AjusteVendaPedidoLojaRequest(
        @NotNull @DecimalMin("0") BigDecimal valorTotal,
        @NotEmpty List<@Valid Item> itens) {

    public record Item(
            @NotNull Long produtoId,
            @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
            @NotNull @DecimalMin("0") BigDecimal valorUnitario) {
    }
}
