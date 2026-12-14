package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AnalyticsLojaResponse(
        LocalDate de,
        LocalDate ate,
        BigDecimal faturamento,
        long pedidosPagos,
        BigDecimal ticketMedio,
        long pedidosCancelados,
        long pedidosDevolvidos,
        long carrinhos,
        long carrinhosFinalizados,
        /** Percentual de carrinhos com item que viraram pedido. */
        BigDecimal conversao,
        List<Dia> porDia,
        List<Produto> maisVendidos) {

    public record Dia(LocalDate dia, BigDecimal faturamento, long pedidos) {}

    public record Produto(String sku, String nome, BigDecimal quantidade, BigDecimal valor) {}
}
