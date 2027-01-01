package br.com.cactusdigital.erp.compras.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** {@code valorCredito} é o que não coube em título aberto: o fornecedor fica devendo. */
public record DevolucaoCompraResponse(
        Long id, Long pedidoId, LocalDate dataDevolucao, String motivo,
        BigDecimal valorTotal, BigDecimal valorAbatido, BigDecimal valorCredito, List<Item> itens,
        java.time.Instant estornadaEm, String motivoEstorno) {

    public record Item(Long pedidoCompraItemId, Long produtoId, BigDecimal quantidade, BigDecimal valor) {
    }
}
