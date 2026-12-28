package br.com.cactusdigital.erp.compras.client;

import java.math.BigDecimal;
import java.util.List;

/** Espelha {@code financeiro-service.AbaterDevolucaoRequest}. */
public record AbaterDevolucaoClientRequest(
        Long devolucaoId, Long empresaId, Long pedidoCompraId, List<Long> importacaoIds, BigDecimal valor) {
}
