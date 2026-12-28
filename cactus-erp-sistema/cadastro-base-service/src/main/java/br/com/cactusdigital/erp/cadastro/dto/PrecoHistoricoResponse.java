package br.com.cactusdigital.erp.cadastro.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record PrecoHistoricoResponse(Long id, BigDecimal precoAnterior, BigDecimal precoNovo, String origem,
        String usuario, Instant data) {
}
