package br.com.cactusdigital.erp.vendas.dto;

/** Terminal de PDV que já enviou venda: a chave é empresa + dispositivo + id do terminal. */
public record TerminalPdvResponse(String pdvDispositivoId, Long pdvCaixaId, String pdvCaixaNome) {
}
