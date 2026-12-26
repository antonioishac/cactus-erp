package br.com.cactusdigital.erp.compras.dto;

import java.math.BigDecimal;

/** Fornecedor e condições do item de compra mais recente de cada produto. */
public record UltimaCompraResponse(
        Long produtoId, Long fornecedorId, BigDecimal valorUnitario, Long unidadeCompraId,
        BigDecimal fatorConversaoEstoque) {
}
