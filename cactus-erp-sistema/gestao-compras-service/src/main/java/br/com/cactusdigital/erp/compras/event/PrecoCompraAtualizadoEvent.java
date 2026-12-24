package br.com.cactusdigital.erp.compras.event;

import java.math.BigDecimal;

/** Último preço pago por um produto, gravado no cadastro só depois do commit da entrada. */
public record PrecoCompraAtualizadoEvent(Long produtoId, BigDecimal valorCompra, BigDecimal valorCusto) {
}
