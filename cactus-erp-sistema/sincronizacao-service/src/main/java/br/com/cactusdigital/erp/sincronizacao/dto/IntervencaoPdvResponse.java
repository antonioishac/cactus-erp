package br.com.cactusdigital.erp.sincronizacao.dto;

import java.time.Instant;

/** Liberação pedida ao atendente num quiosque de autoatendimento (quem liberou, motivo, quanto o cliente esperou). */
public record IntervencaoPdvResponse(
        Long id,
        Long lojaId,
        String dispositivoId,
        String dataSolicitacao,
        String tipo,
        String motivo,
        String resultado,
        String operadorLiberador,
        String caixa,
        Long tempoEsperaMs,
        Instant recebidoEm) {
}
