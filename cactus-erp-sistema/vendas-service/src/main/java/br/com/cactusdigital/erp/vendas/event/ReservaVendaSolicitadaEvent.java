package br.com.cactusdigital.erp.vendas.event;

import br.com.cactusdigital.erp.vendas.client.ReservaClientRequest;
import java.util.List;

public record ReservaVendaSolicitadaEvent(Long vendaId, List<ReservaClientRequest.Item> itens) {
}
