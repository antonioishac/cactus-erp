package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

public record SaldoEnderecoResponse(Long enderecoId, String codigo, BigDecimal quantidade) {
}
