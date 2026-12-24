package br.com.cactusdigital.erp.bi.dto;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record MaisVendidosResponse(LocalDate inicio, LocalDate fim, LocalDate inicioAnterior, LocalDate fimAnterior,
                                   BigDecimal valorTotal, BigDecimal valorTotalAnterior, boolean comMargem,
                                   PageResponse<MaisVendidoItemResponse> itens,
                                   List<VendaFaixaResponse> porHora, List<VendaFaixaResponse> porDiaSemana) {
}
