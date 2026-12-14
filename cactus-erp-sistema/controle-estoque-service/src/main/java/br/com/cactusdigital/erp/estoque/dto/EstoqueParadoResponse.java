package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Produto com saldo e sem nenhuma saída no período; {@code ultimaSaida} nula = nunca saiu. */
public record EstoqueParadoResponse(
        Long produtoId,
        String produtoNome,
        BigDecimal quantidade,
        BigDecimal valorImobilizado,
        Instant ultimaSaida) {
}
