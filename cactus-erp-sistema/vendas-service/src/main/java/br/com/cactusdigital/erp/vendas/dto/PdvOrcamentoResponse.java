package br.com.cactusdigital.erp.vendas.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Orçamento aprovado como o caixa precisa ver. */
public record PdvOrcamentoResponse(Long id, String codigo, LocalDate validade, Long clienteId, Long vendedorId,
        String vendedorNome, BigDecimal valorFrete, BigDecimal valorTotal, List<Item> itens) {

    public record Item(Long produtoId, BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal valorDesconto) {}
}
