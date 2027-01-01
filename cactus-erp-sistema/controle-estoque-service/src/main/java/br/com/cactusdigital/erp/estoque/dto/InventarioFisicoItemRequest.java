package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.NotNull;

/** Linha incluída durante a contagem: lote achado na prateleira sem saldo na abertura, ou sobra sem lote. */
public record InventarioFisicoItemRequest(@NotNull Long produtoId, Long loteId) {
}
