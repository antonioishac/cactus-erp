package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaItemResponse;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/** {@link DanfeNfeService}: gera o PDF de verdade com o template Jasper; só nota autorizada/cancelada é impressa. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DanfeNfeServiceTest {

    @Mock private NotaFiscalEletronicaService notaService;
    @Mock private CadastroClient cadastroClient;

    private NotaFiscalEletronicaResponse nota(SituacaoNotaFiscal situacao) {
        NotaFiscalEletronicaItemResponse item = new NotaFiscalEletronicaItemResponse(1L, 1, 5L, "Refrigerante Cactus Cola 2L", null, "22021000",
                "5102", "UN", new BigDecimal("2"), new BigDecimal("8.50"), new BigDecimal("17.00"), null, "00", null,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                new BigDecimal("17.00"), null, null, new BigDecimal("3.00"));
        return new NotaFiscalEletronicaResponse(7L, 3L, null, null, null, 1L, 9L, null, "55", "1", 10L, "35261011222333000181550010000000101234567890",
                "135260000000010", null, null, null, Instant.parse("2026-12-15T13:00:00Z"), AmbienteFiscal.HOMOLOGACAO, new BigDecimal("17.00"),
                null, null, null, null, null, null, null, null, situacao, null, null, "100", List.of(item), null, null, null,
                Instant.parse("2026-12-16T12:00:00Z"), 3, "Caixa", new BigDecimal("10.500"), new BigDecimal("11.250"));
    }

    private DanfeNfeService servico() {
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(new EmpresaFiscalDTO(1L, "Cactus Digital LTDA", "Cactus", "11222333000181", "123",
                "3", null, "Rua A", "10", null, "Centro", "01001000", "São Paulo", "SP", 3550308, 35));
        when(cadastroClient.buscarCliente(anyLong())).thenReturn(new ClienteFiscalDTO(9L, "Maria da Silva", "FISICA", "12345678909", null, null, List.of(), null));
        return new DanfeNfeService(notaService, cadastroClient, new ReportEngine());
    }

    @Test
    void notaAutorizadaGeraPdfValido() throws Exception {
        when(notaService.buscarPorId(7L)).thenReturn(nota(SituacaoNotaFiscal.AUTORIZADA));

        byte[] pdf = servico().gerar(7L);

        java.nio.file.Files.write(java.nio.file.Path.of("target", "danfe-exemplo.pdf"), pdf);
        assertThat(pdf.length).isGreaterThan(1000);
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    }

    @Test
    void pdfContemChaveFormatadaEDadosDoDanfe() throws Exception {
        when(notaService.buscarPorId(7L)).thenReturn(nota(SituacaoNotaFiscal.AUTORIZADA));

        byte[] pdf = servico().gerar(7L);

        com.lowagie.text.pdf.PdfReader reader = new com.lowagie.text.pdf.PdfReader(pdf);
        StringBuilder sb = new StringBuilder();
        com.lowagie.text.pdf.parser.PdfTextExtractor extrator = new com.lowagie.text.pdf.parser.PdfTextExtractor(reader);
        for (int i = 1; i <= reader.getNumberOfPages(); i++) {
            sb.append(extrator.getTextFromPage(i)).append(' ');
        }
        assertThat(sb.toString().replaceAll("\\s+", " "))
                .contains("3526 1011 2223 3300 0181 5500 1000 0000 1012 3456 7890")
                .contains("DANFE")
                .contains("RECEBEMOS DE Cactus Digital LTDA")
                .contains("Maria da Silva")
                .contains("Venda de mercadoria")
                .contains("BASE DE CÁLCULO DO ICMS")
                .contains("VALOR DO FRETE")
                .contains("9 - Sem transporte")
                .contains("DADOS ADICIONAIS")
                .contains("16/12/2026 09:00")
                .contains("3 Caixa")
                .contains("11,250")
                .contains("Folha 1 de 1");
    }

    @Test
    void formataChaveEmGruposDeQuatro() {
        assertThat(DanfeNfeService.formatarChave("35261011222333000181550010000000101234567890"))
                .isEqualTo("3526 1011 2223 3300 0181 5500 1000 0000 1012 3456 7890");
        assertThat(DanfeNfeService.formatarChave("123")).isEqualTo("123");
    }

    @Test
    void destinatarioNaoResolvidoNaoDerrubaOPdf() {
        when(notaService.buscarPorId(7L)).thenReturn(nota(SituacaoNotaFiscal.CANCELADA));
        DanfeNfeService servico = servico();
        when(cadastroClient.buscarCliente(anyLong())).thenThrow(new IllegalStateException("cadastro fora do ar"));

        assertThat(servico.gerar(7L)).isNotEmpty();
    }

    @Test
    void notaNaoAutorizadaNaoTemDanfe() {
        when(notaService.buscarPorId(7L)).thenReturn(nota(SituacaoNotaFiscal.RASCUNHO));

        assertThatThrownBy(() -> servico().gerar(7L)).isInstanceOf(ConflictException.class);
    }
}
