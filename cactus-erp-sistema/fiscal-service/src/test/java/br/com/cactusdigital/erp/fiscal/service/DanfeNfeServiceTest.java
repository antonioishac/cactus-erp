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
import java.util.Optional;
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
        return nota(situacao, "00", null);
    }

    private NotaFiscalEletronicaResponse nota(SituacaoNotaFiscal situacao, String cst, String csosn) {
        NotaFiscalEletronicaItemResponse item = new NotaFiscalEletronicaItemResponse(1L, 1, 5L, "Refrigerante Cactus Cola 2L", null, "22021000",
                "5102", "UN", new BigDecimal("2"), new BigDecimal("8.50"), new BigDecimal("17.00"), null, cst, csosn,
                null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null,
                new BigDecimal("17.00"), null, null, new BigDecimal("3.00"));
        return new NotaFiscalEletronicaResponse(7L, 3L, null, null, null, 1L, 9L, null, "55", "1", 10L, "35261011222333000181550010000000101234567890",
                "135260000000010", null, null, null, Instant.parse("2026-12-15T13:00:00Z"), AmbienteFiscal.HOMOLOGACAO, new BigDecimal("17.00"),
                null, null, null, null, null, null, null, null, situacao, null, null, "100", List.of(item), null, null, null,
                Instant.parse("2026-12-16T12:00:00Z"), 3, "Caixa", new BigDecimal("10.500"), new BigDecimal("11.250"));
    }

    private static final String NOME_HOMOLOGACAO = "NF-E EMITIDA EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL";

    private String crt = "3";

    private DanfeNfeService servico() {
        when(cadastroClient.buscarEmpresa(1L)).thenReturn(new EmpresaFiscalDTO(1L, "Cactus Digital LTDA", "Cactus", "11222333000181", "123",
                crt, null, "Rua A", "10", null, "Centro", "01001000", "São Paulo", "SP", 3550308, 35));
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
                .contains(NOME_HOMOLOGACAO)
                .doesNotContain("Maria da Silva")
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

    private String textoDoPdf() throws Exception {
        com.lowagie.text.pdf.PdfReader reader = new com.lowagie.text.pdf.PdfReader(servico().gerar(7L));
        StringBuilder sb = new StringBuilder();
        com.lowagie.text.pdf.parser.PdfTextExtractor extrator = new com.lowagie.text.pdf.parser.PdfTextExtractor(reader);
        for (int i = 1; i <= reader.getNumberOfPages(); i++) {
            sb.append(extrator.getTextFromPage(i)).append(' ');
        }
        return sb.toString().replaceAll("\\s+", " ");
    }

    private static final String XML_AUTORIZADO = """
            <nfeProc xmlns="http://www.portalfiscal.inf.br/nfe" versao="4.00"><NFe><infNFe>
            <dest><CPF>12345678909</CPF><xNome>NOME QUE FOI NO XML</xNome></dest>
            <det nItem="1"><imposto><ICMS><ICMSSN102><orig>5</orig><CSOSN>102</CSOSN></ICMSSN102></ICMS></imposto></det>
            <transp><modFrete>9</modFrete></transp>
            <cobr><fat><nFat>10</nFat></fat>
            <dup><nDup>001</nDup><dVenc>2027-01-14</dVenc><vDup>8.50</vDup></dup>
            <dup><nDup>002</nDup><dVenc>2027-02-13</dVenc><vDup>8.50</vDup></dup></cobr>
            <infAdic><infCpl>TEXTO COMPLEMENTAR DO XML</infCpl></infAdic>
            </infNFe></NFe><protNFe><infProt><dhRecbto>2026-12-15T10:02:07-03:00</dhRecbto></infProt></protNFe></nfeProc>
            """;

    @Test
    void danfeCopiaDoXmlNomeProtocoloOrigemFaturaEInformacoesComplementares() throws Exception {
        when(notaService.buscarPorId(7L)).thenReturn(nota(SituacaoNotaFiscal.AUTORIZADA, null, "102"));
        when(notaService.xmlProcessadoSeHouver(7L)).thenReturn(Optional.of(XML_AUTORIZADO));

        assertThat(textoDoPdf())
                .contains("NOME QUE FOI NO XML", "135260000000010 - 15/12/2026 10:02:07", "O/CSOSN", "5102")
                .contains("FATURA / DUPLICATAS", "001 14/01/2027", "002 13/02/2027")
                .contains("TEXTO COMPLEMENTAR DO XML", "9 - Sem transporte", "Sem transporte")
                .doesNotContain("Sem transportador", "retirada");
    }

    @Test
    void documentosECepSaemMascaradosESemFaturaNaoHaQuadro() throws Exception {
        when(notaService.buscarPorId(7L)).thenReturn(nota(SituacaoNotaFiscal.AUTORIZADA));

        assertThat(textoDoPdf())
                .contains("11.222.333/0001-81", "123.456.789-09", "01001-000", "O/CST", "VALOR TOTAL DA NOTA")
                .doesNotContain("DUPLICATAS", "SIMPLES NACIONAL");
    }

    @Test
    void emitenteDoSimplesTemOTextoObrigatorioMesmoSemInfCplNoXml() throws Exception {
        crt = "1";
        when(notaService.buscarPorId(7L)).thenReturn(nota(SituacaoNotaFiscal.AUTORIZADA, null, "102"));

        assertThat(textoDoPdf())
                .contains("DOCUMENTO EMITIDO POR ME OU EPP OPTANTE PELO SIMPLES NACIONAL.")
                .contains("NÃO GERA DIREITO A CRÉDITO FISCAL DE IPI.");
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
