package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.List;

public record AbaterDevolucaoRequest(
        @NotNull Long devolucaoId,
        @NotNull Long empresaId,
        @NotNull Long pedidoCompraId,
        List<Long> importacaoIds,
        @NotNull @Positive BigDecimal valor) {
}
