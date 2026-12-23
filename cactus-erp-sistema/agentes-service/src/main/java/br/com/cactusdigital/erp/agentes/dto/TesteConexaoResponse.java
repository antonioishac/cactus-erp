package br.com.cactusdigital.erp.agentes.dto;

/** Resultado do teste de conexão; a mensagem é sempre genérica (nunca devolve o corpo do provedor nem a chave). */
public record TesteConexaoResponse(boolean ok, String mensagem) {
}
