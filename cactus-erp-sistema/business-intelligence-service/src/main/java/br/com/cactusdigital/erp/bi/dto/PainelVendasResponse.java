package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Painel do dono: dia e mês até a data de referência, contra o mês anterior no mesmo trecho, e a meta.
 * Sem meta, {@code meta}, {@code percentualAtingido} e {@code necessarioPorDia} são nulos (o último também no fim do mês).
 */
public record PainelVendasResponse(
        LocalDate dataReferencia,
        BigDecimal vendidoNoDia,
        int vendasNoDia,
        BigDecimal vendidoNoMes,
        BigDecimal mesAnteriorMesmoPeriodo,
        Variacao variacaoMes,
        BigDecimal projecaoMes,
        BigDecimal meta,
        BigDecimal percentualAtingido,
        BigDecimal necessarioPorDia) {
}
