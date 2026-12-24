package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/** Custo médio de um produto na empresa: ponderado pelo saldo dos depósitos (sem saldo, o da última movimentação). */
public record CustoMedioResponse(Long produtoId, BigDecimal custoMedio) {
}
