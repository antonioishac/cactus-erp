package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.constraints.NotNull;

/** O pedido da loja não guarda o código IBGE do município de entrega. */
public record GerarNfeDePedidoRequest(@NotNull Integer codigoIbgeMunicipio) {
}
