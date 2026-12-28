package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.EtapaDelivery;
import jakarta.validation.constraints.NotNull;

public record EtapaPedidoRequest(@NotNull EtapaDelivery etapa) {
}
