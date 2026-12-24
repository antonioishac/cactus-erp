package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;

/** faixa: hora (0-23) ou dia da semana (1 = segunda ... 7 = domingo). */
public record VendaFaixaResponse(int faixa, BigDecimal quantidade, BigDecimal valor) {
}
