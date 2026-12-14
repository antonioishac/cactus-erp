package br.com.cactusdigital.erp.compras.dto;

/** Média de dias entre o pedido e o primeiro recebimento do produto. */
public record PrazoEntregaResponse(Long produtoId, int dias, int pedidos) {}
