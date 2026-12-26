package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.bi.dto.MaisVendidoItemResponse;
import br.com.cactusdigital.erp.bi.dto.OrdemMaisVendidos;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import java.math.BigDecimal;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MaisVendidosServiceTest {

    private static MaisVendidosService.Total total(int quantidade, int valor) {
        return new MaisVendidosService.Total(BigDecimal.valueOf(quantidade), BigDecimal.valueOf(valor));
    }

    @Test
    void comparaMesmoTrechoEMontaAltaQuedaComMargem() {
        var agora = ZonedDateTime.of(2026, 3, 31, 10, 0, 0, 0, ZoneId.of("America/Sao_Paulo"));
        var mes = MaisVendidosService.janela(PeriodoMaisVendidos.MES, agora);
        var anterior = MaisVendidosService.anterior(PeriodoMaisVendidos.MES, mes);
        assertThat(anterior.inicio()).hasToString("2026-02-01");
        assertThat(anterior.fim()).hasToString("2026-02-28");

        var atual = Map.of(1L, total(10, 100));
        var antes = Map.of(1L, total(5, 50), 2L, total(1, 30));
        var alta = MaisVendidosService.montar(atual, antes, Map.of(1L, BigDecimal.valueOf(6)), OrdemMaisVendidos.ALTA);
        assertThat(alta).singleElement().satisfies(i -> {
            assertThat(i.variacaoPercentual()).isEqualByComparingTo("100");
            assertThat(i.margem()).isEqualByComparingTo("40");
        });
        var queda = MaisVendidosService.montar(atual, antes, Map.of(), OrdemMaisVendidos.QUEDA);
        assertThat(queda).singleElement().satisfies(i -> assertThat(i.produtoId()).isEqualTo(2L));
        assertThat(MaisVendidosService.montar(atual, antes, Map.of(), OrdemMaisVendidos.FATURAMENTO)).hasSize(1);
    }

    @Test
    void geraPdfEExcel() {
        var um = BigDecimal.ONE;
        var dados = List.of(new MaisVendidoItemResponse(1, 1L, "Pão", um, um, um, um, null, null, null));
        for (var formato : List.of(ReportFormat.PDF, ReportFormat.XLSX)) {
            assertThat(new ReportEngine().gerar(getClass().getClassLoader(), "reports/mais-vendidos.jrxml", dados,
                    new HashMap<>(), formato)).isNotEmpty();
        }
    }
}
