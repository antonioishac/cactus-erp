package br.com.cactusdigital.erp.loja.dto;

import java.math.BigDecimal;
import java.util.List;

/** Opções de parcelamento no cartão para o total do pedido ({@code totalPedido}). */
public record ParcelamentoResponse(BigDecimal totalPedido, List<Opcao> opcoes) {

    public record Opcao(int parcelas, BigDecimal valorParcela, BigDecimal total, BigDecimal juros, boolean semJuros) {
    }
}
