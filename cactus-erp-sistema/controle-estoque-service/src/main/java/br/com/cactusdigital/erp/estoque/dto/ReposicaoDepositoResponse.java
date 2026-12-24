package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/** Produto x depósito no ponto de pedido ou abaixo dele. */
public record ReposicaoDepositoResponse(
        Long produtoId, String produtoNome, Long depositoId, String depositoNome, BigDecimal quantidadeDisponivel,
        BigDecimal estoqueMinimo, BigDecimal pontoPedido, BigDecimal estoqueMaximo, BigDecimal quantidadeSugerida) {
}
