package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RelatorioSaldoJrxmlTest {

    @Test
    void relatorioDeSaldoCompilaEGeraComAColunaBloqueada() {
        byte[] pdf = new ReportEngine().gerar(getClass().getClassLoader(), "reports/saldo-estoque.jrxml",
                List.of(), Map.of(), ReportFormat.PDF);

        assertThat(pdf).isNotEmpty();
    }
}
