package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Campos de custo, CMV e margem vêm nulos sem CUSTO_CONSULTAR. {@code truncado}: há mais ordens que o limite lido.
 * {@code aviso}: producao-service fora do ar; quantidades e custos de produção vêm nulos. */
public record IndicadoresProducaoResponse(LocalDate inicio, LocalDate fim, boolean comCusto, boolean truncado,
        BigDecimal quantidadeBoa, BigDecimal quantidadeRefugo, BigDecimal rendimentoPercentual, BigDecimal custoReal,
        BigDecimal desvioPercentual, BigDecimal cmv, List<Produto> produtos, String aviso) {

    public record Produto(Long produtoId, String nome, BigDecimal quantidadeBoa, BigDecimal quantidadeRefugo,
            BigDecimal rendimentoPercentual, BigDecimal custoPrevisto, BigDecimal custoReal, BigDecimal desvioPercentual,
            BigDecimal valorVendido, BigDecimal cmv, BigDecimal margem, BigDecimal margemPercentual) {
    }
}
