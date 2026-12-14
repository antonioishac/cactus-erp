package br.com.cactusdigital.erp.financeiro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dinheiro que faltou na conferência de um caixa do PDV. */
public record FaltaCaixaResponse(Long id, String contaNome, LocalDate dataMovimento, BigDecimal valor) {
}
