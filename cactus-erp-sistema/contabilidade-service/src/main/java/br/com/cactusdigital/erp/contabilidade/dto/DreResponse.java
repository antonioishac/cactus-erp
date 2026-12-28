package br.com.cactusdigital.erp.contabilidade.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** DRE gerencial do período, comparada com o período imediatamente anterior de mesma duração. */
public record DreResponse(
        LocalDate inicioAnterior,
        LocalDate fimAnterior,
        List<Linha> receitas,
        List<Linha> despesas,
        BigDecimal totalReceitas,
        BigDecimal totalReceitasAnterior,
        BigDecimal totalDespesas,
        BigDecimal totalDespesasAnterior,
        BigDecimal resultado,
        BigDecimal resultadoAnterior) {

    public record Linha(Long contaId, String codigo, String nome, String grupo, BigDecimal valor, BigDecimal valorAnterior) {
    }
}
