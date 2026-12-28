package br.com.cactusdigital.erp.financeiro.dto;

import java.math.BigDecimal;

/** Uma faixa da régua de atraso dos títulos em aberto. */
public record FaixaAtrasoResponse(String faixa, long quantidade, BigDecimal valorSaldo, BigDecimal valorAtualizado) {
}
