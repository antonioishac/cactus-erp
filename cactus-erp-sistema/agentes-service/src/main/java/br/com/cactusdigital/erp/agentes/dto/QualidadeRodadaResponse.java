package br.com.cactusdigital.erp.agentes.dto;

import java.util.List;

/** Resultado de uma rodada do agente de qualidade: o que foi analisado, o que o modelo gastou e as sugestões geradas. */
public record QualidadeRodadaResponse(
        Long execucaoId,
        int produtosAnalisados,
        int sugestoesGeradas,
        int resolvidasPeloModelo,
        long tokensEntrada,
        long tokensSaida,
        List<QualidadeSugestaoResponse> sugestoes) {
}
