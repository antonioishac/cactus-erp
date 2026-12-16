package br.com.cactusdigital.erp.mobile.dto;

import java.time.Instant;

public record AlertaHistoricoResponse(
        Long id,
        String tipo,
        String chave,
        String titulo,
        String detalhe,
        boolean grave,
        Instant primeiraOcorrencia,
        Instant ultimaOcorrencia,
        Instant resolvidoEm,
        boolean lido) {}
