package br.com.cactusdigital.erp.vendas.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Pedido pago da loja virtual. */
public record VendaPedidoLojaRequest(
        @NotNull Long pedidoId,
        @NotNull Long empresaId,
        @NotNull Long clienteId,
        @NotNull Long vendedorId,
        @NotNull Long condicoesPagamentoId,
        @NotNull Long notaFiscalTipoId,
        @NotNull Long formaPagamentoId,
        @NotNull LocalDate dataVenda,
        @NotNull @DecimalMin("0") BigDecimal valorFrete,
        @NotNull @DecimalMin("0") BigDecimal valorTotal,
        @NotEmpty List<@Valid Item> itens) {

    public record Item(
            @NotNull Long produtoId,
            @NotNull Long depositoId,
            @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
            @NotNull @DecimalMin("0") BigDecimal valorUnitario) {
    }
}
