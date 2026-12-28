package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;

/** Uma linha do ranking (vendedor, produto ou forma de pagamento). {@code valorAnterior} e
 * {@code variacao} só vêm preenchidos com {@code comparar=true}. {@code quantidadeItens} só faz
 * sentido para produto (zero nos outros eixos). Margem (só com CUSTO_CONSULTAR, produto e vendedor) considera
 * apenas os itens com custo conhecido; nula quando não há nenhum. */
public record FaturamentoDimensaoItemResponse(
        String chave,
        String nome,
        Long quantidadeVendas,
        BigDecimal quantidadeItens,
        BigDecimal valor,
        BigDecimal ticketMedio,
        BigDecimal participacaoPercentual,
        BigDecimal valorAnterior,
        Variacao variacao,
        BigDecimal margem,
        BigDecimal margemPercentual) {
}
