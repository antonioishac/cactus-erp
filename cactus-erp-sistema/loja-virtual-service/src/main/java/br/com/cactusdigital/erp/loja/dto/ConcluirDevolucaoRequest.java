package br.com.cactusdigital.erp.loja.dto;

/** @param reporEstoque false quando a mercadoria voltou sem condição de venda */
public record ConcluirDevolucaoRequest(boolean reporEstoque) {
}
