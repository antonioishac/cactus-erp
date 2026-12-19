package br.com.cactusdigital.erp.agentes.llm;

/** Texto do modelo e o consumo em tokens (base do limite mensal e do custo por empresa). */
public record RespostaModelo(String texto, long tokensEntrada, long tokensSaida) {
}
