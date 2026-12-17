package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Saldo somado (todos os depósitos da empresa) de um produto cujo saldo mudou desde um cursor —
 * base do pull de saldo ERP → PDV. {@code dataAtualizacao} é a maior data entre os depósitos do
 * produto e serve de cursor para a próxima rodada.
 */
public record SaldoAlteradoResponse(
        Long produtoId,
        BigDecimal quantidadeTotal,
        BigDecimal quantidadeReservada,
        BigDecimal quantidadeDisponivel,
        Instant dataAtualizacao) {
}
