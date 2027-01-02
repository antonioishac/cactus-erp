package br.com.cactuserp.pdv.service.fiscal;

import br.com.cactuserp.pdv.entity.LojaConfiguracao;
import br.com.cactuserp.pdv.entity.PdvTotalTipoPagamento;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.nfe.NFTipoEmissao;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNota;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * NFC-e (modelo 65) gerada pelo PDV, assinada e conferida contra o <b>XSD oficial</b> ({@link AssinadorNfce} valida o
 * lote), incluindo o QR Code v3 — normal e de contingência offline. Certificado autoassinado gerado pelo {@code keytool}
 * do JDK: o XSD exige a assinatura, a cadeia ICP-Brasil é a SEFAZ que valida.
 */
class NfceDocumentoBuilderTest {

    private static CertificadosNfceProvider.CertificadoA1 certificado;

    private final NfceDocumentoBuilder builder = new NfceDocumentoBuilder();
    private final AssinadorNfce assinador = new AssinadorNfce();

    @BeforeAll
    static void gerarCertificado(@TempDir Path pasta) throws Exception {
        Path arquivo = pasta.resolve("loja.p12");
        String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
        Process processo = new ProcessBuilder(keytool, "-genkeypair", "-alias", "loja", "-keyalg", "RSA", "-keysize", "2048",
                "-dname", "CN=LOJA TESTE:11222333000181", "-validity", "2", "-storetype", "PKCS12",
                "-keystore", arquivo.toString(), "-storepass", "senha123", "-keypass", "senha123").redirectErrorStream(true).start();
        assertThat(processo.waitFor()).as(new String(processo.getInputStream().readAllBytes())).isZero();
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(arquivo)) {
            keyStore.load(in, "senha123".toCharArray());
        }
        certificado = new CertificadosNfceProvider.CertificadoA1(keyStore, "senha123", "loja", (X509Certificate) keyStore.getCertificate("loja"));
    }

    @Test
    void regimeNormalOnlineComDescontoAcrescimoTrocoECartaoPassaNoXsd() {
        PdvVendaCabecalho cupom = cupom(41L, "12345678909");
        List<PdvVendaDetalhe> itens = List.of(
                item(1L, "2", "10.00", "1.00", "0", "00", "18.00", "1.65", "7.60"),   // bruto 20, líquido 19
                item(2L, "1.250", "8.00", "0", "0.50", "60", null, null, null));      // bruto 10, líquido 10.50
        // vNF = 30 - 1 + 0.50 = 29.50; pagos 20 cartão + 10 dinheiro = 30 → troco 0.50
        List<PdvTotalTipoPagamento> pagamentos = List.of(pagamento("03", "Cartão de crédito", "20.00"), pagamento("01", "Dinheiro", "10.00"));

        AssinadorNfce.DocumentoNfceAssinado doc = assinar(dados(cupom, loja("3"), itens, pagamentos, NFTipoEmissao.EMISSAO_NORMAL));

        assertThat(doc.chaveAcesso()).hasSize(44).startsWith("35").contains("65" + "005" + "000000123");
        assertThat(doc.qrCode()).endsWith("?p=" + doc.chaveAcesso() + "|3|2").contains("homologacao.nfce.fazenda.sp.gov.br");
        assertThat(doc.xmlLote())
                .contains("<mod>65</mod>", "<tpEmis>1</tpEmis>", "<tpImp>4</tpImp>", "<indPres>1</indPres>", "<indFinal>1</indFinal>")
                .contains("<xProd>" + NfceDocumentoBuilder.DESCRICAO_HOMOLOGACAO + "</xProd>")
                .contains("<xNome>" + NfceDocumentoBuilder.NOME_HOMOLOGACAO + "</xNome>", "<CPF>12345678909</CPF>")
                .contains("<CFOP>5102</CFOP>", "<CFOP>5405</CFOP>", "<ICMS60><orig>0</orig><CST>60</CST></ICMS60>")
                .contains("<vDesc>1.00</vDesc>", "<vOutro>0.50</vOutro>", "<vNF>29.50</vNF>")
                .contains("<card><tpIntegra>2</tpIntegra></card>", "<vTroco>0.50</vTroco>")
                .contains("<infNFeSupl><qrCode>", "<urlChave>")
                .doesNotContain("<dhCont>");
    }

    @Test
    void contingenciaOfflineLevaDhContXJustEQrCodeAssinadoEPassaNoXsd() {
        PdvVendaCabecalho cupom = cupom(42L, null);
        List<PdvVendaDetalhe> itens = List.of(item(1L, "3", "9.99", "0", "0", "40", null, null, null));
        LocalDateTime entrada = LocalDateTime.of(2026, 11, 1, 10, 0, 0);
        NfceDocumentoBuilder.DadosNfce dados = new NfceDocumentoBuilder.DadosNfce(cupom, loja("3"), itens,
                List.of(pagamento("01", "Dinheiro", "50.00")), Map.of(), 5, 124L, LocalDateTime.of(2026, 11, 1, 10, 5, 0), false,
                NFTipoEmissao.CONTIGENCIA_OFFLINE, entrada, "Contingencia offline: SEFAZ sem resposta (timeout)", null);

        AssinadorNfce.DocumentoNfceAssinado doc = assinar(dados);

        String[] parametros = doc.qrCode().substring(doc.qrCode().indexOf("?p=") + 3).split("\\|", -1);
        assertThat(parametros).hasSize(8);
        assertThat(parametros[1]).isEqualTo("3");
        assertThat(parametros[3]).isEqualTo("01");          // dia da emissão
        assertThat(parametros[4]).isEqualTo("29.97");       // vNF
        assertThat(parametros[5]).isEmpty();                 // consumidor não identificado
        assertThat(parametros[7]).isNotBlank();              // assinatura com o certificado
        assertThat(doc.chaveAcesso().charAt(34)).as("tpEmis na chave").isEqualTo('9');
        assertThat(doc.xmlLote()).contains("<tpEmis>9</tpEmis>", "<dhCont>2026-11-01T10:00:00-03:00</dhCont>",
                "<xJust>Contingencia offline: SEFAZ sem resposta (timeout)</xJust>", "<vTroco>20.03</vTroco>").doesNotContain("<dest>");
    }

    @Test
    void simplesNacionalComCsosnPassaNoXsd() {
        PdvVendaDetalhe item = item(1L, "1", "5.00", "0", "0", null, null, null, null);
        item.getProduto().setCsosn("102");

        AssinadorNfce.DocumentoNfceAssinado doc = assinar(dados(cupom(43L, null), loja("1"), List.of(item),
                List.of(pagamento("17", "PIX", "5.00")), NFTipoEmissao.EMISSAO_NORMAL));

        assertThat(doc.xmlLote()).contains("<CRT>1</CRT>", "<ICMSSN102><orig>0</orig><CSOSN>102</CSOSN></ICMSSN102>",
                "<PISOutr><CST>49</CST>", "<tPag>17</tPag>").doesNotContain("<vTroco>");
    }

    @Test
    void cstDeIcmsSemSuporteERecusadoComOMotivo() {
        PdvVendaDetalhe item = item(1L, "1", "5.00", "0", "0", "10", null, null, null);

        assertThatThrownBy(() -> builder.construir(dados(cupom(44L, null), loja("3"), List.of(item),
                List.of(pagamento("01", "Dinheiro", "5.00")), NFTipoEmissao.EMISSAO_NORMAL)))
                .isInstanceOf(NfceConfiguracaoException.class).hasMessageContaining("CST de ICMS 10");
    }

    @Test
    void pagamentoMenorQueOTotalERecusado() {
        PdvVendaDetalhe item = item(1L, "1", "5.00", "0", "0", "40", null, null, null);

        assertThatThrownBy(() -> builder.construir(dados(cupom(45L, null), loja("3"), List.of(item),
                List.of(pagamento("01", "Dinheiro", "4.99")), NFTipoEmissao.EMISSAO_NORMAL)))
                .isInstanceOf(NfceConfiguracaoException.class).hasMessageContaining("menores que o total");
    }

    @Test
    void lojaSemDadosDoEmitenteERecusadaListandoOQueFalta() {
        LojaConfiguracao loja = loja("3");
        loja.setInscricaoEstadual(null);
        loja.setCodigoIbgeCidade(null);

        assertThatThrownBy(() -> builder.construir(dados(cupom(46L, null), loja, List.of(item(1L, "1", "5.00", "0", "0", "40", null, null, null)),
                List.of(pagamento("01", "Dinheiro", "5.00")), NFTipoEmissao.EMISSAO_NORMAL)))
                .hasMessageContaining("inscrição estadual").hasMessageContaining("código IBGE da cidade");
    }

    @Test
    void codigoNumericoEDeterministicoEDifereEntreNormalEOffline() {
        String normal = NfceDocumentoBuilder.codigoNumerico(41L, 123L, NFTipoEmissao.EMISSAO_NORMAL);
        assertThat(normal).hasSize(8).isEqualTo(NfceDocumentoBuilder.codigoNumerico(41L, 123L, NFTipoEmissao.EMISSAO_NORMAL));
        assertThat(NfceDocumentoBuilder.codigoNumerico(41L, 123L, NFTipoEmissao.CONTIGENCIA_OFFLINE)).isNotEqualTo(normal);
    }

    // ================================================================ IBS/CBS (Reforma Tributária)

    @Test
    void ibsCbsRegimeNormalGeraGrupoUbETotalW03EPassaNoXsd() {
        PdvVendaDetalhe integral = item(1L, "2", "10.00", "1.00", "0", "00", "18.00", "1.65", "7.60");
        integral.getProduto().setCstIbsCbs("000");
        integral.getProduto().setClassificacaoIbsCbs("000001");
        PdvVendaDetalhe isento = item(2L, "1", "8.00", "0", "0", "40", null, null, null);
        isento.getProduto().setCstIbsCbs("410");
        isento.getProduto().setClassificacaoIbsCbs("410999");
        PdvVendaDetalhe semDado = item(3L, "1", "5.00", "0", "0", "40", null, null, null);

        AssinadorNfce.DocumentoNfceAssinado doc = assinar(dados(cupom(60L, null), loja("3"), List.of(integral, isento, semDado),
                List.of(pagamento("01", "Dinheiro", "100.00")), NFTipoEmissao.EMISSAO_NORMAL));

        // base = 20 - 1 - PIS 0,31 - COFINS 1,44 - ICMS 3,42 = 13,83 -> IBS UF 0,01 (0,1%), CBS 0,12 (0,9%)
        assertThat(doc.xmlLote())
                .contains("<IBSCBS><CST>000</CST><cClassTrib>000001</cClassTrib><gIBSCBS><vBC>13.83</vBC>",
                        "<pIBSUF>0.10</pIBSUF><vIBSUF>0.01</vIBSUF>", "<pCBS>0.90</pCBS><vCBS>0.12</vCBS>")
                .contains("<IBSCBS><CST>410</CST><cClassTrib>410999</cClassTrib></IBSCBS>")
                .contains("<IBSCBSTot><vBCIBSCBS>13.83</vBCIBSCBS>");
        assertThat(count(doc.xmlLote(), "<IBSCBS>")).as("item sem classificação não leva o grupo").isEqualTo(2);
    }

    @Test
    void ibsCbsNaoGeraGrupoParaSimplesNemSemClassificacaoNemComReducaoSemPercentual() {
        PdvVendaDetalhe simples = item(1L, "1", "5.00", "0", "0", null, null, null, null);
        simples.getProduto().setCsosn("102");
        simples.getProduto().setCstIbsCbs("000");
        simples.getProduto().setClassificacaoIbsCbs("000001");
        assertThat(assinar(dados(cupom(61L, null), loja("1"), List.of(simples), List.of(pagamento("17", "PIX", "5.00")),
                NFTipoEmissao.EMISSAO_NORMAL)).xmlLote()).doesNotContain("<IBSCBS");

        PdvVendaDetalhe reducao = item(1L, "1", "5.00", "0", "0", "40", null, null, null);
        reducao.getProduto().setCstIbsCbs("200");
        reducao.getProduto().setClassificacaoIbsCbs("200001");
        PdvVendaDetalhe semDado = item(2L, "1", "5.00", "0", "0", "40", null, null, null);
        assertThat(assinar(dados(cupom(62L, null), loja("3"), List.of(reducao, semDado), List.of(pagamento("01", "Dinheiro", "10.00")),
                NFTipoEmissao.EMISSAO_NORMAL)).xmlLote()).doesNotContain("<IBSCBS");
    }

    @Test
    void ibsCbsCst200GeraGRedEPassaNoXsd() {
        PdvVendaDetalhe item = item(1L, "1", "1000.00", "0", "0", "40", null, null, null);
        item.getProduto().setCstIbsCbs("200");
        item.getProduto().setClassificacaoIbsCbs("200025");
        item.getProduto().setPercReducaoIbs(new BigDecimal("60"));
        item.getProduto().setPercReducaoCbs(new BigDecimal("100"));

        String xml = assinar(dados(cupom(65L, null), loja("3"), List.of(item), List.of(pagamento("01", "Dinheiro", "1000.00")),
                NFTipoEmissao.EMISSAO_NORMAL)).xmlLote();

        // IBS-UF 0,1% com 60% de redução = 0,04% -> 0,40; CBS 0,9% com 100% = 0
        assertThat(xml).contains("<gRed><pRedAliq>60.00</pRedAliq><pAliqEfet>0.04</pAliqEfet></gRed><vIBSUF>0.40</vIBSUF>",
                "<gRed><pRedAliq>100.00</pRedAliq><pAliqEfet>0.00</pAliqEfet></gRed><vCBS>0.00</vCBS>");
    }

    @Test
    void ibsCbsDesligadoPorFlagNaoGeraGrupo() {
        PdvVendaDetalhe item = item(1L, "1", "5.00", "0", "0", "40", null, null, null);
        item.getProduto().setCstIbsCbs("000");
        item.getProduto().setClassificacaoIbsCbs("000001");
        NFNota nota = new NfceDocumentoBuilder(false).construir(dados(cupom(63L, null), loja("3"), List.of(item),
                List.of(pagamento("01", "Dinheiro", "5.00")), NFTipoEmissao.EMISSAO_NORMAL));
        assertThat(nota.getInfo().getItens().get(0).getImposto().getIbsCbs()).isNull();
    }

    @Test
    void ibsCbsEm2028SemAliquotaOficialERecusado() {
        PdvVendaDetalhe item = item(1L, "1", "5.00", "0", "0", "40", null, null, null);
        item.getProduto().setCstIbsCbs("000");
        item.getProduto().setClassificacaoIbsCbs("000001");
        NfceDocumentoBuilder.DadosNfce em2026 = dados(cupom(64L, null), loja("3"), List.of(item),
                List.of(pagamento("01", "Dinheiro", "5.00")), NFTipoEmissao.EMISSAO_NORMAL);
        NfceDocumentoBuilder.DadosNfce em2027 = new NfceDocumentoBuilder.DadosNfce(em2026.cupom(), em2026.loja(), em2026.itens(),
                em2026.pagamentos(), em2026.siglasUnidade(), em2026.serie(), em2026.numero(), LocalDateTime.of(2028, 1, 5, 10, 0, 0),
                false, NFTipoEmissao.EMISSAO_NORMAL, null, null, null);

        assertThatThrownBy(() -> builder.construir(em2027)).isInstanceOf(NfceConfiguracaoException.class)
                .hasMessageContaining("alíquota oficial").hasMessageContaining("2028");
    }

    /** Até 28/02/2027 PIS/Cofins continuam (e saem da base de IBS/CBS); de 01/03 em diante não vão no XML. */
    @Test
    void pisCofinsSomemEm01De03De2027EAliquotasDe2027Valem() {
        PdvVendaDetalhe item = item(1L, "1", "100.00", "0", "0", "40", null, null, null);
        item.getProduto().setCstIbsCbs("000");
        item.getProduto().setClassificacaoIbsCbs("000001");
        item.setTaxaPis(new BigDecimal("1.65"));
        item.setValorPis(new BigDecimal("1.65"));
        NfceDocumentoBuilder.DadosNfce base = dados(cupom(65L, null), loja("3"), List.of(item),
                List.of(pagamento("01", "Dinheiro", "100.00")), NFTipoEmissao.EMISSAO_NORMAL);

        var fevereiro = builder.construir(em(base, LocalDateTime.of(2027, 2, 28, 23, 0))).getInfo().getItens().get(0).getImposto();
        assertThat(fevereiro.getPis()).isNotNull();
        assertThat(fevereiro.getIbsCbs().getGIBSCBS().getVBC()).isEqualTo("98.35");

        NFNota marco = builder.construir(em(base, LocalDateTime.of(2027, 3, 1, 8, 0)));
        var imposto = marco.getInfo().getItens().get(0).getImposto();
        assertThat(imposto.getPis()).isNull();
        assertThat(imposto.getCofins()).isNull();
        assertThat(imposto.getIbsCbs().getGIBSCBS().getVBC()).isEqualTo("100.00");
        assertThat(imposto.getIbsCbs().getGIBSCBS().getGCBS().getVCBS()).isEqualTo("10.40");
        assertThat(marco.getInfo().getTotal().getIcmsTotal().getValorPIS()).isEqualTo("0.00");
    }

    private static NfceDocumentoBuilder.DadosNfce em(NfceDocumentoBuilder.DadosNfce d, LocalDateTime emissao) {
        return new NfceDocumentoBuilder.DadosNfce(d.cupom(), d.loja(), d.itens(), d.pagamentos(), d.siglasUnidade(),
                d.serie(), d.numero(), emissao, false, NFTipoEmissao.EMISSAO_NORMAL, null, null, null);
    }

    /** NT 2026.005, CRT 1: cAtivSN + gTribSN sem gIBSCBS, totais W59h, válido no XSD oficial PL_010i em vigor. */
    @Test
    void simplesNacional2027LevaCAtivSnEGTribSnEPassaNoXsdOficial() throws Exception {
        PdvVendaDetalhe item = item(1L, "2", "50.00", "10.00", "0", null, null, null, null);
        item.getProduto().setCsosn("102");
        item.getProduto().setCstIbsCbs("000");
        item.getProduto().setClassificacaoIbsCbs("000001");
        NfceDocumentoBuilder comSn = new NfceDocumentoBuilder(true, new SimplesNacionalNfceProperties(true, LocalDate.of(2026, 1, 1),
                "01", null, List.of(new SimplesNacionalNfceProperties.Vigencia(LocalDate.of(2026, 1, 1), new BigDecimal("0.1234"),
                new BigDecimal("1.5")))));
        NfceDocumentoBuilder.DadosNfce dados = dados(cupom(80L, null), loja("1"), List.of(item),
                List.of(pagamento("01", "Dinheiro", "90.00")), NFTipoEmissao.EMISSAO_NORMAL);

        String xml = assinador.assinar(comSn.construir(dados), new PdvNfceConfig(DFUnidadeFederativa.SP, DFAmbiente.HOMOLOGACAO,
                dados.tipoEmissao(), certificado, null, 8_000), 80L).xmlLote();

        assertThat(xml).contains("<cAtivSN>01</cAtivSN>",
                "<gTribSN><gIBSSN><pIBSSN>0.1234</pIBSSN><vIBSSN>0.11</vIBSSN></gIBSSN><gCBSSN><pCBSSN>1.50</pCBSSN><vCBSSN>1.35</vCBSSN></gCBSSN></gTribSN>",
                "<IBSCBSTot><vBCIBSCBS>0.00</vBCIBSCBS><gTribSN><vIBSSN>0.11</vIBSSN><vCBSSN>1.35</vCBSSN></gTribSN></IBSCBSTot>").doesNotContain("<gIBSCBS>");
        validarNoSchemaOficial(xml);
        // Desligado (padrão): nada muda.
        assertThat(assinar(dados).xmlLote()).doesNotContain("<cAtivSN>", "<IBSCBS>");
    }

    /** XSD oficial copiado no fiscal-service do mesmo monorepo. */
    private static void validarNoSchemaOficial(String xmlLote) throws Exception {
        java.io.File xsd = new java.io.File(
                "../cactus-erp-sistema/fiscal-service/src/test/resources/schemas/oficial/PL_010i_v1.03/NFe/nfe_v4.00.xsd");
        org.junit.jupiter.api.Assumptions.assumeTrue(xsd.isFile(), "schema oficial do ERP ausente");
        var fabrica = javax.xml.parsers.DocumentBuilderFactory.newInstance();
        fabrica.setNamespaceAware(true);
        var documento = fabrica.newDocumentBuilder().parse(new org.xml.sax.InputSource(new java.io.StringReader(xmlLote)));
        var nfe = documento.getElementsByTagNameNS("http://www.portalfiscal.inf.br/nfe", "NFe").item(0);
        javax.xml.validation.SchemaFactory.newInstance(javax.xml.XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(xsd).newValidator()
                .validate(new javax.xml.transform.dom.DOMSource(nfe));
    }

    private static int count(String texto, String trecho) {
        return texto.split(java.util.regex.Pattern.quote(trecho), -1).length - 1;
    }

    // ================================================================ DANFE NFC-e

    @Test
    void danfeNormalTemTodasAsDivisoesEOQrCodeDoXml() throws Exception {
        AssinadorNfce.DocumentoNfceAssinado doc = assinar(dados(cupom(70L, "12345678909"), loja("3"),
                List.of(item(1L, "2", "10.00", "1.00", "0", "00", "18.00", "1.65", "7.60"),
                        item(2L, "1.250", "8.00", "0", "0.50", "60", null, null, null)),
                List.of(pagamento("03", "Cartao", "20.00"), pagamento("01", "Dinheiro", "10.00")), NFTipoEmissao.EMISSAO_NORMAL));
        String autorizado = "<nfeProc xmlns=\"http://www.portalfiscal.inf.br/nfe\">"
                + doc.xmlLote().substring(doc.xmlLote().indexOf("<NFe"), doc.xmlLote().indexOf("</NFe>") + 6)
                + "<protNFe><infProt><dhRecbto>2026-11-01T10:05:03-03:00</dhRecbto><nProt>135260000000001</nProt></infProt></protNFe></nfeProc>";

        List<DanfceCupom.Bloco> blocos = DanfceCupom.montar(autorizado, null);

        assertThat(texto(blocos)).contains("CNPJ 11.222.333/0001-81", "DANFE NFC-e", "EMITIDA EM AMBIENTE DE HOMOLOGACAO",
                "Qtde. total de itens", "VALOR A PAGAR R$", "29,50", "Cartao de Credito", "Troco R$",
                "Consulte pela Chave de Acesso em", "CONSUMIDOR CPF 123.456.789-09", "NFC-e n. 000000123 Serie 005",
                "Protocolo de autorizacao: 135260000000001").doesNotContain("CONTINGENCIA");
        assertThat(texto(blocos).replaceAll("\\s", "")).contains(doc.chaveAcesso());
        assertThat(qrDe(blocos)).isEqualTo(doc.qrCode());
        assertThat(blocos).allSatisfy(b -> assertThat(b.tipo() == DanfceCupom.Tipo.QRCODE || b.texto().length() <= DanfceCupom.COLUNAS).isTrue());
        desenhar(blocos, "danfce-pdv-normal.png");
    }

    @Test
    void danfeDeContingenciaAvisaPendenteDeAutorizacaoEIdentificaAVia() throws Exception {
        AssinadorNfce.DocumentoNfceAssinado doc = assinar(new NfceDocumentoBuilder.DadosNfce(cupom(71L, null), loja("3"),
                List.of(item(1L, "3", "9.99", "0", "0", "40", null, null, null)), List.of(pagamento("01", "Dinheiro", "50.00")),
                Map.of(), 5, 124L, LocalDateTime.of(2026, 11, 1, 10, 5, 0), false, NFTipoEmissao.CONTIGENCIA_OFFLINE,
                LocalDateTime.of(2026, 11, 1, 10, 0, 0), "Contingencia offline: SEFAZ sem resposta (timeout)", null));

        List<DanfceCupom.Bloco> blocos = DanfceCupom.montar(doc.xmlLote(), DanfceCupom.VIA_ESTABELECIMENTO);

        assertThat(texto(blocos)).contains("EMITIDA EM CONTINGENCIA", "Pendente de autorizacao", "CONSUMIDOR NAO IDENTIFICADO",
                "Via Estabelecimento", "Troco R$").doesNotContain("Protocolo");
        assertThat(qrDe(blocos)).isEqualTo(doc.qrCode());
        byte[] escpos = new br.com.cactuserp.pdv.service.EscPosBuilder().qrCode(doc.qrCode(), 4).build();
        assertThat(new String(escpos, java.nio.charset.StandardCharsets.ISO_8859_1)).contains(doc.qrCode());
        desenhar(blocos, "danfce-pdv-contingencia.png");
    }

    private static String texto(List<DanfceCupom.Bloco> blocos) {
        return blocos.stream().filter(b -> b.tipo() != DanfceCupom.Tipo.QRCODE).map(DanfceCupom.Bloco::texto)
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    private static String qrDe(List<DanfceCupom.Bloco> blocos) {
        return blocos.stream().filter(b -> b.tipo() == DanfceCupom.Tipo.QRCODE).findFirst().orElseThrow().texto();
    }

    /** Só com {@code -Ddanfce.render=<pasta>}: desenha a bobina (80 mm, 203 dpi) para conferência visual. */
    private static void desenhar(List<DanfceCupom.Bloco> blocos, String nome) throws Exception {
        String pasta = System.getProperty("danfce.render");
        if (pasta == null) {
            return;
        }
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(576, blocos.size() * 26 + 700,
                java.awt.image.BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(java.awt.Color.BLACK);
        int y = 24;
        for (DanfceCupom.Bloco b : blocos) {
            if (b.tipo() == DanfceCupom.Tipo.QRCODE) {
                int modulo = b.texto().length() > 200 ? 4 : 5;
                var qr = com.google.zxing.qrcode.encoder.Encoder.encode(b.texto(), com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M)
                        .getMatrix();
                int x0 = (576 - qr.getWidth() * modulo) / 2;
                for (int i = 0; i < qr.getWidth(); i++) {
                    for (int j = 0; j < qr.getHeight(); j++) {
                        if (qr.get(i, j) == 1) {
                            g.fillRect(x0 + i * modulo, y + j * modulo, modulo, modulo);
                        }
                    }
                }
                y += qr.getHeight() * modulo + 40;
            } else {
                g.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, b.negrito() ? java.awt.Font.BOLD : java.awt.Font.PLAIN, 21));
                int x = b.alinhamento() == 1 ? (576 - g.getFontMetrics().stringWidth(b.texto())) / 2 : 20;
                g.drawString(b.texto(), x, y);
                y += 26;
            }
        }
        g.dispose();
        javax.imageio.ImageIO.write(img.getSubimage(0, 0, 576, Math.min(y + 20, img.getHeight())), "png", new java.io.File(pasta, nome));
    }

    // ================================================================ montagem

    private AssinadorNfce.DocumentoNfceAssinado assinar(NfceDocumentoBuilder.DadosNfce dados) {
        NFNota nota = builder.construir(dados);
        return assinador.assinar(nota, new PdvNfceConfig(DFUnidadeFederativa.SP, DFAmbiente.HOMOLOGACAO, dados.tipoEmissao(),
                certificado, null, 8_000), dados.cupom().getId());
    }

    private static NfceDocumentoBuilder.DadosNfce dados(PdvVendaCabecalho cupom, LojaConfiguracao loja, List<PdvVendaDetalhe> itens,
                                                        List<PdvTotalTipoPagamento> pagamentos, NFTipoEmissao tipo) {
        return new NfceDocumentoBuilder.DadosNfce(cupom, loja, itens, pagamentos, Map.of(10L, "KG"), 5, 123L,
                LocalDateTime.of(2026, 11, 1, 10, 5, 0), false, tipo, null, null,
                new FiscalPdvProperties.ResponsavelTecnico("11222333000181", "Suporte Cactus", "fiscal@cactus.com.br", "11999990000"));
    }

    private static PdvVendaCabecalho cupom(Long id, String cpf) {
        PdvVendaCabecalho cupom = new PdvVendaCabecalho();
        cupom.setId(id);
        cupom.setCpfCnpjCliente(cpf);
        cupom.setNomeCliente(cpf != null ? "Consumidor" : null);
        return cupom;
    }

    private static LojaConfiguracao loja(String crt) {
        LojaConfiguracao loja = new LojaConfiguracao();
        loja.setCnpj("11222333000181");
        loja.setInscricaoEstadual("111222333444");
        loja.setRazaoSocial("Cactus Mercado Ltda");
        loja.setNomeFantasia("Cactus Mercado");
        loja.setCrt(crt);
        loja.setLogradouro("Rua das Flores");
        loja.setNumero("100");
        loja.setBairro("Centro");
        loja.setCep("01001000");
        loja.setCidade("Sao Paulo");
        loja.setCodigoIbgeCidade(3550308L);
        loja.setUf("SP");
        loja.setTelefone("(11) 3333-4444");
        return loja;
    }

    private static PdvVendaDetalhe item(Long produtoId, String quantidade, String unitario, String desconto, String acrescimo, String cst,
                                        String taxaIcms, String taxaPis, String taxaCofins) {
        Produto produto = new Produto();
        produto.setId(produtoId);
        produto.setDescricao("Produto " + produtoId);
        produto.setCodigoNcm("22021000");
        produto.setProdutoUnidade(10L);
        BigDecimal bruto = new BigDecimal(quantidade).multiply(new BigDecimal(unitario));
        BigDecimal liquido = bruto.subtract(new BigDecimal(desconto)).add(new BigDecimal(acrescimo));
        PdvVendaDetalhe detalhe = new PdvVendaDetalhe();
        detalhe.setProduto(produto);
        detalhe.setGtin("7891234567895");
        detalhe.setQuantidade(new BigDecimal(quantidade));
        detalhe.setValorUnitario(new BigDecimal(unitario));
        detalhe.setValorDesconto(new BigDecimal(desconto));
        detalhe.setValorAcrescimo(new BigDecimal(acrescimo));
        detalhe.setValorTotal(liquido);
        detalhe.setCst(cst);
        if (taxaIcms != null) {
            detalhe.setValorBaseIcms(liquido);
            detalhe.setTaxaIcms(new BigDecimal(taxaIcms));
            detalhe.setValorIcms(liquido.multiply(new BigDecimal(taxaIcms)).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP));
        }
        if (taxaPis != null) {
            detalhe.setTaxaPis(new BigDecimal(taxaPis));
            detalhe.setValorPis(liquido.multiply(new BigDecimal(taxaPis)).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP));
            detalhe.setTaxaCofins(new BigDecimal(taxaCofins));
            detalhe.setValorCofins(liquido.multiply(new BigDecimal(taxaCofins)).divide(BigDecimal.valueOf(100), 2, java.math.RoundingMode.HALF_UP));
        }
        return detalhe;
    }

    private static PdvTotalTipoPagamento pagamento(String tPag, String descricao, String valor) {
        TipoPagamento tipo = new TipoPagamento();
        tipo.setCodigoPagamentoNfce(tPag);
        tipo.setDescricao(descricao);
        PdvTotalTipoPagamento pagamento = new PdvTotalTipoPagamento();
        pagamento.setPdvTipoPagamento(tipo);
        pagamento.setValor(new BigDecimal(valor));
        pagamento.setEstorno("N");
        return pagamento;
    }

    @SuppressWarnings("unused")
    private static List<PdvVendaDetalhe> lista(PdvVendaDetalhe... itens) {
        return new ArrayList<>(List.of(itens));
    }
}
