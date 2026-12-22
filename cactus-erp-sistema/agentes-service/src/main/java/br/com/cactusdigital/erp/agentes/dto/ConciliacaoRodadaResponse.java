package br.com.cactusdigital.erp.agentes.dto;

import java.util.List;

/** Resultado de uma rodada de sugestões: o que foi analisado, o que o modelo gastou e as sugestões geradas. */
public record ConciliacaoRodadaResponse(
        Long execucaoId,
        int itensExtratoAnalisados,
        int sugestoesGeradas,
        int desempatesModelo,
        long tokensEntrada,
        long tokensSaida,
        List<ConciliacaoSugestaoResponse> sugestoes) {
}
