package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ItemDevolucaoRequest(@NotNull Long itemPedidoId, @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
        Long varianteTrocaId) {
}
