package br.com.cactusdigital.erp.vendas.dto;

import java.math.BigDecimal;

/** Operador do PDV muito acima dos demais. {@code tipo}: CANCELAMENTO (% das vendas) ou DESCONTO (% sobre produtos). */
public record AnomaliaOperadorResponse(String pdvDispositivoId, Long pdvOperadorId, String tipo,
        BigDecimal percentualOperador, BigDecimal percentualDemais, long vendas, long canceladas) {
}
