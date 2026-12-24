package br.com.cactusdigital.erp.vendas.client;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ReservaClientRequest(List<Item> itens, Instant expiraEm, boolean parcial) {

    public record Item(Long produtoId, Long depositoId, BigDecimal quantidade) {
    }
}
