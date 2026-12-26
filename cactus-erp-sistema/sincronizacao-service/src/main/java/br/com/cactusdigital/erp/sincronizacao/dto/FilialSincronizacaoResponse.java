package br.com.cactusdigital.erp.sincronizacao.dto;

/** Mirror parcial de {@code EmpresaResponse} (cadastro-base-service). */
public record FilialSincronizacaoResponse(Long id, String razaoSocial, String nomeFantasia, String cnpj) {
}
