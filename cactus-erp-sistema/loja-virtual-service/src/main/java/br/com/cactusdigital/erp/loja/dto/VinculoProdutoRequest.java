package br.com.cactusdigital.erp.loja.dto;

/** @param produtoErpId nulo desfaz o vínculo (preço e estoque voltam a ser manuais) */
public record VinculoProdutoRequest(Long produtoErpId) {
}
