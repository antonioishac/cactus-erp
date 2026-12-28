package br.com.cactusdigital.erp.financeiro.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Saldo de caixa projetado dia a dia a partir do saldo atual das contas. */
public record ProjecaoCaixaResponse(
        BigDecimal saldoAtual,
        BigDecimal vencidoAReceber,
        BigDecimal vencidoAPagar,
        BigDecimal saldoFinal,
        BigDecimal menorSaldo,
        LocalDate dataMenorSaldo,
        LocalDate primeiraDataNegativa,
        List<Dia> dias) {

    public record Dia(LocalDate data, BigDecimal entradas, BigDecimal saidas, BigDecimal saldo) {
    }
}
