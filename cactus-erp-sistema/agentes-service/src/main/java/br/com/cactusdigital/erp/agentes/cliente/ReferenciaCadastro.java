package br.com.cactusdigital.erp.agentes.cliente;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Item de tabela de apoio do cadastro: unidade (sigla), marca/subgrupo (nome) ou NCM (código). Campos que não se aplicam vêm nulos. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReferenciaCadastro(Long id, String nome, String sigla, String codigo) {
}
