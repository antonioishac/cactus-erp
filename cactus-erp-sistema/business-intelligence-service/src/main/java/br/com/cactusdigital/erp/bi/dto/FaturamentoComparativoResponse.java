package br.com.cactusdigital.erp.bi.dto;

/** Faturamento do período contra o período imediatamente anterior de mesma duração. */
public record FaturamentoComparativoResponse(
        PeriodoResponse periodoAtual,
        PeriodoResponse periodoAnterior,
        FaturamentoIndicadorResponse atual,
        FaturamentoIndicadorResponse anterior,
        Variacao quantidadeVendas,
        Variacao valorBruto,
        Variacao valorLiquido,
        Variacao ticketMedio) {
}
