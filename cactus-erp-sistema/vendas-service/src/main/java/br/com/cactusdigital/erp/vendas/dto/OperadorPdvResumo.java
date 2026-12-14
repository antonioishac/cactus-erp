package br.com.cactusdigital.erp.vendas.dto;

import java.math.BigDecimal;

/** Totais de um operador no período; desconto e produtos só contam vendas fechadas. */
public record OperadorPdvResumo(String pdvDispositivoId, Long pdvOperadorId, Long vendas, Long canceladas,
        BigDecimal desconto, BigDecimal produtos) {
}
