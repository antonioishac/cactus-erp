package br.com.cactusdigital.erp.sincronizacao.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Mirror de {@code SaldoAlteradoResponse} (controle-estoque-service): saldo da loja de um produto cujo saldo mudou. */
public record SaldoAlteradoSincronizacaoResponse(
        Long produtoId,
        BigDecimal quantidadeTotal,
        BigDecimal quantidadeReservada,
        BigDecimal quantidadeDisponivel,
        Instant dataAtualizacao) {
}
