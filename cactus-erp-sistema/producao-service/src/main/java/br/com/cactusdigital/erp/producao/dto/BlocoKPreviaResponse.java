package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Dados de produção do período para conferência dos registros K230/K235. Não é o arquivo do SPED. */
public record BlocoKPreviaResponse(List<Producao> k230, List<Consumo> k235, List<String> avisos) {

    /** {@code fim} nulo: ordem ainda aberta no fim do período. */
    public record Producao(Long ordemId, Long produtoId, String codigo, String nome, String unidade, LocalDate inicio,
            LocalDate fim, BigDecimal quantidade) {
    }

    public record Consumo(Long ordemId, LocalDate data, Long produtoId, String codigo, String nome, String unidade,
            BigDecimal quantidade, boolean foraDoPlanejado) {
    }
}
