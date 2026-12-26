package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/** Saldo de um produto num depósito de filial acessível; custo nulo sem CUSTO_CONSULTAR naquela empresa. */
public record SaldoFilialResponse(Long empresaId, Long depositoId, String depositoNome, BigDecimal quantidade,
        BigDecimal quantidadeReservada, BigDecimal quantidadeBloqueada, BigDecimal quantidadeDisponivel,
        BigDecimal custoMedioPonderado) {
}
