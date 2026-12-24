package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;

/** Margem nula: sem permissão de custo ou produto sem custo médio. variacaoPercentual nula: não vendia antes. */
public record MaisVendidoItemResponse(int posicao, Long produtoId, String nome, BigDecimal quantidade, BigDecimal quantidadeAnterior,
                                      BigDecimal valor, BigDecimal valorAnterior, BigDecimal variacaoPercentual,
                                      BigDecimal margem, BigDecimal margemPercentual) {
}
