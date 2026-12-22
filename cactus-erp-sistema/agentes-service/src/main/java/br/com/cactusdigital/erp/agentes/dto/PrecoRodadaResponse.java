package br.com.cactusdigital.erp.agentes.dto;

import java.util.List;

/** Resultado de uma rodada do agente de preço: o que foi analisado, o que o modelo gastou e as sugestões geradas. */
public record PrecoRodadaResponse(
        Long execucaoId,
        int produtosAnalisados,
        int produtosSemCustoOuPreco,
        int sugestoesGeradas,
        int comentariosModelo,
        long tokensEntrada,
        long tokensSaida,
        List<PrecoSugestaoResponse> sugestoes) {
}
