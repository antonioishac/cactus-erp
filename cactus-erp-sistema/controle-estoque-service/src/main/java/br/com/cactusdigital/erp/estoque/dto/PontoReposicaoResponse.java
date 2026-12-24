package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

public record PontoReposicaoResponse(
        Long id, Long produtoId, String produtoNome, Long depositoId, String depositoNome,
        BigDecimal estoqueMinimo, BigDecimal estoqueMaximo, BigDecimal pontoPedido) {
}
