package br.com.cactusdigital.erp.compras.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** O que o fornecedor vê: apenas a própria cotação. */
public record CotacaoPublicaResponse(
        String descricao, String prazoEntrega, String condicoesPagamento,
        Instant expiraEm, Instant respondidoEm, List<Item> itens) {

    public record Item(Long produtoId, String produto, BigDecimal quantidade, BigDecimal valorUnitario) {
    }
}
