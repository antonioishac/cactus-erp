package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DanfceServiceTest {

    private static final String CHAVE = "35261011222333000181650010000000101000000019";

    private final NotaFiscalConsumidorService notas = mock(NotaFiscalConsumidorService.class);
    private final CadastroClient cadastro = mock(CadastroClient.class);

    private DanfceService servico(Map<String, String> urls, String csc) {
        NotaFiscalConsumidor nota = NotaFiscalConsumidor.builder().empresaId(1L).serie("1").numero(10L)
                .ambiente(AmbienteFiscal.HOMOLOGACAO).situacao(SituacaoNotaFiscal.AUTORIZADA).chaveAcesso(CHAVE)
                .valorTotal(new BigDecimal("25.00")).dataEmissao(Instant.parse("2026-12-24T12:00:00Z")).build();
        nota.getItens().add(NotaFiscalConsumidorItem.builder().numeroItem(1).descricao("Camiseta")
                .quantidade(BigDecimal.ONE).valorUnitario(new BigDecimal("25")).valorTotal(new BigDecimal("25")).build());
        when(notas.buscarEntidade(7L)).thenReturn(nota);
        when(cadastro.buscarEmpresa(1L)).thenReturn(new EmpresaFiscalDTO(1L, "Cactus Digital LTDA", "Cactus", "11222333000181",
                "123", "1", null, "Rua A", "10", null, "Centro", "01001000", "São Paulo", "SP", 3550308, 35));
        when(cadastro.buscarConfiguracaoFiscal(1L)).thenReturn(new EmpresaConfiguracaoFiscalDTO(1L, null, null, "HOMOLOGACAO",
                null, null, null, null, "1", 11L, null, null, null, null, null, null, null, null, csc, "000001"));
        LojaVirtualClient loja = mock(LojaVirtualClient.class);
        PedidoLojaClienteDTO pedido = mock(PedidoLojaClienteDTO.class);
        when(pedido.clienteCpf()).thenReturn("12345678909");
        when(pedido.clienteNome()).thenReturn("Maria da Silva");
        when(pedido.formaPagamento()).thenReturn("PIX");
        when(loja.buscarPedido(org.mockito.ArgumentMatchers.any())).thenReturn(pedido);
        return new DanfceService(notas, cadastro, new ReportEngine(), new DanfceService.Urls(urls, urls), loja);
    }

    @Test
    void geraPdfComAsDivisoesUsandoAsUrlsOficiaisDeSaoPaulo() throws Exception {
        byte[] pdf = servico(Map.of(), "CSC-DE-TESTE").gerar(7L);

        java.nio.file.Files.write(java.nio.file.Path.of("target", "danfce-exemplo.pdf"), pdf);
        String texto = new com.lowagie.text.pdf.parser.PdfTextExtractor(new com.lowagie.text.pdf.PdfReader(pdf))
                .getTextFromPage(1).replaceAll("\\s+", " ");
        assertThat(texto).contains("CNPJ 11.222.333/0001-81", "DANFE NFC-e", "HOMOLOGAÇÃO", "VALOR A PAGAR", "PIX",
                "homologacao.nfce.fazenda.sp.gov.br", "CONSUMIDOR CPF 123.456.789-09", "NFC-e nº 10");
    }

    @Test
    void semCscRecusaEmVezDeInventar() {
        assertThatThrownBy(() -> servico(Map.of("SP", "https://exemplo.invalid/q"), null).gerar(7L)).hasMessageContaining("CSC");
    }

    @Test
    void conteudoDoQrCodeSegueAVersao2SemExporOCsc() {
        String conteudo = DanfceService.conteudoQrCode("https://exemplo.invalid/q", CHAVE, 2, "000001", "SEGREDO");

        assertThat(conteudo).startsWith("https://exemplo.invalid/q?p=" + CHAVE + "|2|2|1|").doesNotContain("SEGREDO");
        assertThat(conteudo.substring(conteudo.lastIndexOf('|') + 1)).matches("[0-9A-F]{40}");
    }
}
