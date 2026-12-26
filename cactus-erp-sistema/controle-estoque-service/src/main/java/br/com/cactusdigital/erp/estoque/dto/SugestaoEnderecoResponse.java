package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/** {@code capacidadeLivre} nula = sem limite. */
public record SugestaoEnderecoResponse(Long enderecoId, String codigo, BigDecimal capacidadeLivre, boolean jaTemProduto) {
}
