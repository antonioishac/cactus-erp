package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Size;

/** Dados opcionais do envio; sem código de rastreio o pedido é enviado do mesmo jeito. */
public record EnvioPedidoRequest(@Size(max = 60) String transportadora, @Size(max = 40) String codigoRastreio) {
}
