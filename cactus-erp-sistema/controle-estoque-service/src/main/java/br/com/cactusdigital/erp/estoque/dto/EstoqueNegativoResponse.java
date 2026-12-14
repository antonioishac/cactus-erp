package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/** Saldo abaixo de zero num depósito: saiu mais do que o ERP sabe que entrou. */
public record EstoqueNegativoResponse(Long produtoId, String produtoNome, String depositoNome, BigDecimal quantidade) {
}
