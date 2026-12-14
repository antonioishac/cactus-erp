package br.com.cactusdigital.erp.loja.dto;

/** @param clienteErpId nulo deixa de gerar título no financeiro */
public record VinculoClienteRequest(Long clienteErpId) {
}
