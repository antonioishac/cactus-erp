package br.com.cactusdigital.erp.bi.dto;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.math.BigDecimal;

/** Ranking paginado de uma dimensão + total do período. Campos de comparação nulos sem {@code comparar=true}. */
public record FaturamentoDimensaoResponse(
        PeriodoResponse periodo,
        PeriodoResponse periodoAnterior,
        BigDecimal valorTotal,
        BigDecimal valorTotalAnterior,
        Variacao variacaoTotal,
        PageResponse<FaturamentoDimensaoItemResponse> itens) {
}
