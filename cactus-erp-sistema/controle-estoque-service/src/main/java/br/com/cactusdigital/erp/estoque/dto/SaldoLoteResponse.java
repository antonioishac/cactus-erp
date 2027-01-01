package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SaldoLoteResponse(Long loteId, String codigo, LocalDate dataValidade, BigDecimal quantidade) {
}
