package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;
import java.util.List;

/** Filiais lado a lado, maior faturamento primeiro. Margem só onde o usuário tem CUSTO_CONSULTAR. */
public record ComparativoFiliaisResponse(PeriodoResponse periodo, PeriodoResponse periodoAnterior, List<Filial> filiais) {

    public record Filial(Long empresaId, String nome, long quantidadeVendas, BigDecimal valorLiquido, BigDecimal ticketMedio,
                         BigDecimal valorAnterior, Variacao variacao, BigDecimal margemPercentual) {
    }
}
