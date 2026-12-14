package br.com.cactusdigital.erp.compras.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Quanto de um produto ainda vai chegar, na unidade de estoque, e a entrega prevista mais próxima. */
public record ProdutoEmPedidoResponse(Long produtoId, BigDecimal quantidade, LocalDate previsao) {}
