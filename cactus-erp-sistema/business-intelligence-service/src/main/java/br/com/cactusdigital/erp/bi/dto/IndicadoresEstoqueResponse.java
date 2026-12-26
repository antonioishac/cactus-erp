package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Indicadores de estoque da empresa no período. Campo nulo = não há dado para calcular (nunca zero presumido); os
 * campos em valor também vêm nulos sem {@code CUSTO_CONSULTAR}.
 */
public record IndicadoresEstoqueResponse(
        LocalDate inicio,
        LocalDate fim,
        boolean comCusto,
        boolean truncado,
        BigDecimal cmv,
        int produtosVendidosSemCusto,
        BigDecimal estoqueMedio,
        int diasComSnapshot,
        BigDecimal giro,
        BigDecimal coberturaDias,
        LocalDate dataValorizacao,
        BigDecimal valorEstoque,
        int produtosAvaliados,
        int produtosEmRuptura,
        int produtosRupturaEm7Dias,
        BigDecimal rupturaPercentual,
        int itensContados,
        BigDecimal acuracidadePercentual,
        int perdasMovimentos,
        BigDecimal perdasQuantidade,
        BigDecimal perdasValor,
        int perdasSemCusto,
        List<Ruptura> rupturas) {

    public record Ruptura(Long produtoId, String nome, int diasAteRuptura, LocalDate dataRuptura, String confianca) {
    }
}
