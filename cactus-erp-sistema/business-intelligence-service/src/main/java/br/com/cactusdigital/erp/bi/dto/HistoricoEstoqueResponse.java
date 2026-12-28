package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Histórico de valorização (por dia) e giro (por mês) de uma empresa. Nulo = sem dado. */
public record HistoricoEstoqueResponse(List<Dia> dias, List<Mes> meses) {

    public record Dia(LocalDate data, BigDecimal valorEstoque, BigDecimal cmv) {
    }

    public record Mes(String mes, BigDecimal cmv, BigDecimal estoqueMedio, BigDecimal giro, int diasComValor) {
    }
}
