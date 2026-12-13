package br.com.cactusdigital.erp.financeiro.event;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Publicado dentro da transação de negócio; só é entregue ao contabilidade-service depois do commit. */
public record ContabilizacaoSolicitadaEvent(
        Long empresaId,
        String evento,
        Long origemId,
        BigDecimal valor,
        LocalDate dataLancamento,
        String numeroDocumento) {
}
