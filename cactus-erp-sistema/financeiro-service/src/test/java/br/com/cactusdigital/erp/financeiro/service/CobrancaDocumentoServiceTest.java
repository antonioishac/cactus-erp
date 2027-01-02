package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.financeiro.dto.BaixaResponse;
import br.com.cactusdigital.erp.financeiro.dto.ContaReceberResponse;
import br.com.cactusdigital.erp.financeiro.entity.OrigemContaReceber;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoTitulo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CobrancaDocumentoServiceTest {

    private final BaixaResponse baixa = new BaixaResponse(7L, LocalDate.of(2027, 1, 2), new BigDecimal("90.00"),
            new BigDecimal("10.00"), null, 1L, null, null, null, null, false, null, null);

    private final ContaReceberResponse titulo = new ContaReceberResponse(3L, 1L, 2L, OrigemContaReceber.VENDA, 5L,
            "Venda #5 - Parcela 1", null, null, null, null, null, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 20),
            null, null, null, null, new BigDecimal("150.00"), new BigDecimal("90.00"), new BigDecimal("10.00"),
            new BigDecimal("50.00"), SituacaoTitulo.PARCIAL, true, 13, BigDecimal.ONE, BigDecimal.ONE,
            new BigDecimal("52.00"), null, List.of(baixa));

    @Test
    void textosDoReciboEDaCobranca() {
        assertThat(CobrancaDocumentoService.textoRecibo(titulo, baixa, "Maria"))
                .contains("Recebemos de Maria", "R$ 90,00", "02/01/2027", "Venda #5 - Parcela 1",
                        "Desconto concedido: R$ 10,00", "Saldo em aberto nesta data de emissão: R$ 50,00");
        assertThat(CobrancaDocumentoService.textoCobranca(titulo, "Olá"))
                .startsWith("Olá\n\n")
                .contains("20/12/2026 (vencido há 13 dia(s))", "Valor em aberto: R$ 52,00");
    }

    @Test
    void modeloDoReciboCompilaEGeraPdf() {
        byte[] pdf = new ReportEngine().gerar(getClass().getClassLoader(), "reports/recibo.jrxml", List.of(),
                Map.of("P_TITULO", "Recibo", "P_CORPO", "linha 1\n\nlinha 2", "P_DATA_GERACAO", "02/01/2027",
                        "P_EMPRESA_NOME", "Cactus", "P_EMITIDO_POR", "teste"), ReportFormat.PDF);
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
    }
}
