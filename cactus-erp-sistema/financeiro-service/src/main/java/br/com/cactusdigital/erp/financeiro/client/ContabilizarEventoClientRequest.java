package br.com.cactusdigital.erp.financeiro.client;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Espelho de {@code contabilidade-service.ContabilizarEventoRequest}; {@code evento} viaja como texto (nome do enum remoto). */
public record ContabilizarEventoClientRequest(
        Long empresaId,
        String evento,
        Long origemId,
        BigDecimal valor,
        LocalDate dataLancamento,
        String numeroDocumento,
        BigDecimal principal,
        BigDecimal juros,
        BigDecimal multa,
        BigDecimal desconto) {

    public ContabilizarEventoClientRequest(Long empresaId, String evento, Long origemId, BigDecimal valor,
            LocalDate dataLancamento, String numeroDocumento) {
        this(empresaId, evento, origemId, valor, dataLancamento, numeroDocumento, null, null, null, null);
    }
}
