package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EnderecoClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.TributacaoResolvidaDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DuplicataNfe;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.service.CalculadoraIbsCbs;
import br.com.cactusdigital.erp.fiscal.service.ExtensoesIbsCbs;
import br.com.cactusdigital.erp.fiscal.service.TributacaoIcmsNfe;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.nfe400.classes.lote.envio.NFLoteEnvio;
import com.fincatto.documentofiscal.nfe400.classes.lote.envio.NFLoteIndicadorProcessamento;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNota;
import com.fincatto.documentofiscal.nfe400.utils.NFGeraChave;
import com.fincatto.documentofiscal.utils.DFAssinaturaDigital;
import com.fincatto.documentofiscal.validadores.DFXMLValidador;
import java.io.InputStream;
import java.io.StringReader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import br.com.cactusdigital.erp.fiscal.service.SimplesNacionalIbsCbs;
import java.time.LocalDate;
import java.util.List;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;
import org.junit.jupiter.api.io.TempDir;

/**
 * Leiaute da NF-e 4.00 gerado por {@link NfeDocumentoBuilder}, conferido contra o <b>XSD oficial</b> (empacotado na
 * biblioteca) depois de assinado — o mesmo passo que {@link SefazEmissorNfe} executa antes de qualquer transmissão. A
 * assinatura usa um certificado autoassinado gerado pelo {@code keytool} do JDK: o XSD exige a assinatura, mas não
 * valida a cadeia ICP-Brasil (isso é a SEFAZ que faz).
 */
class NfeDocumentoBuilderTest {

    private static final AliquotaIbsCbsDTO ALIQUOTAS_2026 =
            new AliquotaIbsCbsDTO(2026, new BigDecimal("0.1000"), new BigDecimal("0.0000"), new BigDecimal("0.9000"));
    private static final ClassificacaoIbsCbsDTO INTEGRAL =
            new ClassificacaoIbsCbsDTO("000001", "000", true, false, BigDecimal.ZERO, BigDecimal.ZERO, null);
    private static final ClassificacaoIbsCbsDTO REDUCAO_60 =
            new ClassificacaoIbsCbsDTO("011001", "011", true, true, new BigDecimal("60.0000"), new BigDecimal("60.0000"), null);
    private static final ClassificacaoIbsCbsDTO DIFERIMENTO =
            new ClassificacaoIbsCbsDTO("510001", "510", true, false, BigDecimal.ZERO, BigDecimal.ZERO, null, false, true);
    private static final ClassificacaoIbsCbsDTO DIFERIMENTO_REDUZIDO =
            new ClassificacaoIbsCbsDTO("515001", "515", true, true, new BigDecimal("60"), new BigDecimal("60"), null, false, true);
    private static final ClassificacaoIbsCbsDTO SUSPENSAO =
            new ClassificacaoIbsCbsDTO("550001", "550", true, false, BigDecimal.ZERO, BigDecimal.ZERO, null, true, true);
    private static final ClassificacaoIbsCbsDTO ZONA_FRANCA =
            new ClassificacaoIbsCbsDTO("200022", "200", true, true, new BigDecimal("100"), new BigDecimal("100"), null, true, true);
    private static final ClassificacaoIbsCbsDTO IMUNIDADE =
            new ClassificacaoIbsCbsDTO("410001", "410", false, false, BigDecimal.ZERO, BigDecimal.ZERO, null);

    private static CactusNFeConfig config;

    private final NfeDocumentoBuilder builder = new NfeDocumentoBuilder(
            new FiscalProperties(false, null, null, new FiscalProperties.ResponsavelTecnico("11222333000181", "Suporte", "fiscal@cactus.com.br", "11999990000")));
    private final CalculadoraIbsCbs calculadora = new CalculadoraIbsCbs();

    @BeforeAll
    static void gerarCertificadoDeTeste(@TempDir Path pasta) throws Exception {
        Path arquivo = pasta.resolve("teste.p12");
        String keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
        Process processo = new ProcessBuilder(keytool, "-genkeypair", "-alias", "teste", "-keyalg", "RSA", "-keysize", "2048",
                "-dname", "CN=EMPRESA TESTE:11222333000181", "-validity", "2", "-storetype", "PKCS12",
                "-keystore", arquivo.toString(), "-storepass", "senha123", "-keypass", "senha123")
                .redirectErrorStream(true).start();
        assertThat(processo.waitFor()).as(new String(processo.getInputStream().readAllBytes())).isZero();

        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(arquivo)) {
            keyStore.load(in, "senha123".toCharArray());
        }
        var certificado = new CertificadoDigitalProvider.CertificadoA1(keyStore, "senha123", "teste", (X509Certificate) keyStore.getCertificate("teste"));
        config = new CactusNFeConfig(DFUnidadeFederativa.SP, DFAmbiente.HOMOLOGACAO, certificado,
                new CadeiaCertificadosProvider.CadeiaCertificados(null, ""));
    }

    @Test
    void regimeNormalComIbsCbsPassaNoXsdDepoisDeAssinado() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem integral = item(1, "2", "50.00", "0", "00");
        integral.setAliquotaIcms(new BigDecimal("18.00"));
        integral.setValorBaseIcms(new BigDecimal("100.00"));
        integral.setValorIcms(new BigDecimal("18.000000"));
        integral.setAliquotaPis(new BigDecimal("1.65"));
        integral.setValorPis(new BigDecimal("1.650000"));
        integral.setAliquotaCofins(new BigDecimal("7.60"));
        integral.setValorCofins(new BigDecimal("7.600000"));
        NotaFiscalEletronicaItem reduzido = item(2, "1", "1000.00", "10.00", "40");
        NotaFiscalEletronicaItem imune = item(3, "1", "50.00", "0", "41");
        calculadora.calcularItem(integral, INTEGRAL, ALIQUOTAS_2026);
        calculadora.calcularItem(reduzido, REDUCAO_60, ALIQUOTAS_2026);
        calculadora.calcularItem(imune, IMUNIDADE, ALIQUOTAS_2026);
        nota.getItens().addAll(List.of(integral, reduzido, imune));
        calculadora.totalizar(nota);

        String xml = assinarEValidar(builder.construir(nota, emitente("3"), destinatario("SP", "123456789012"), null, null));

        assertThat(xml)
                .contains("<xNome>" + NfeDocumentoBuilder.NOME_DESTINATARIO_HOMOLOGACAO + "</xNome>")
                .contains("<tpAmb>2</tpAmb>", "<idDest>1</idDest>", "<indFinal>0</indFinal>", "<indIEDest>1</indIEDest>")
                .contains("<IBSCBS><CST>000</CST><cClassTrib>000001</cClassTrib><gIBSCBS><vBC>72.75</vBC>")
                .contains("<gCBS><pCBS>0.90</pCBS><gRed><pRedAliq>60.00</pRedAliq><pAliqEfet>0.36</pAliqEfet></gRed>")
                .contains("<IBSCBS><CST>410</CST><cClassTrib>410001</cClassTrib></IBSCBS>")
                .contains("<infRespTec><CNPJ>11222333000181</CNPJ>")
                // vProd = 100 + 1000 + 50; vDesc = 10; vNF = 1140
                .contains("<vProd>1150.00</vProd>", "<vDesc>10.00</vDesc>", "<vNF>1140.00</vNF>", "<vPag>1140.00</vPag>")
                .contains("<modFrete>9</modFrete>");
    }

    /** De 01/03/2027 PIS/Cofins não existem: sem os grupos, vPIS/vCOFINS zerados e base de IBS/CBS sem dedução. */
    @Test
    void emissaoApos28DeFevereiroDe2027SaiSemPisCofinsEPassaNoXsd() throws Exception {
        NotaFiscalEletronica nota = nota();
        nota.setDataEmissao(java.time.Instant.parse("2027-03-01T12:00:00Z"));
        NotaFiscalEletronicaItem item = item(1, "1", "100.00", "0", "00");
        item.setAliquotaIcms(new BigDecimal("18.00"));
        item.setValorBaseIcms(new BigDecimal("100.00"));
        item.setValorIcms(new BigDecimal("18.000000"));
        calculadora.calcularItem(item, INTEGRAL, new AliquotaIbsCbsDTO(2027, new BigDecimal("0.0500"),
                new BigDecimal("0.0500"), new BigDecimal("10.4000")));
        nota.getItens().add(item);
        calculadora.totalizar(nota);

        String xml = assinarEValidar(builder.construir(nota, emitente("3"), destinatario("SP", "123456789012"), null, null));

        assertThat(xml).doesNotContain("<PIS>", "<COFINS>")
                .contains("<vPIS>0.00</vPIS>", "<vCOFINS>0.00</vCOFINS>", "<gIBSCBS><vBC>82.00</vBC>", "<pCBS>10.40</pCBS>");
    }

    /**
     * CST com grupos próprios no schema oficial PL_010i: gDif (510/515), gTribRegular (550 e 200022) e totais W03 com vDif.
     * Valores conferidos à mão: base 1000,00 por item; alíquotas de 2026 (IBS-UF 0,1%, IBS-Mun 0%, CBS 0,9%).
     */
    @Test
    void cstComGruposProprios_diferimentoETributacaoRegular_passamNoXsdOficial() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem diferido = item(1, "1", "1000.00", "0", "40");
        NotaFiscalEletronicaItem diferidoReduzido = item(2, "1", "1000.00", "0", "40");
        NotaFiscalEletronicaItem suspenso = item(3, "1", "1000.00", "0", "40");
        NotaFiscalEletronicaItem zonaFranca = item(4, "1", "1000.00", "0", "40");
        ExtensoesIbsCbs diferimento60 = new ExtensoesIbsCbs(new BigDecimal("60"), null);
        ExtensoesIbsCbs regular = new ExtensoesIbsCbs(null, INTEGRAL);
        calculadora.calcularItem(diferido, DIFERIMENTO, ALIQUOTAS_2026, diferimento60);
        calculadora.calcularItem(diferidoReduzido, DIFERIMENTO_REDUZIDO, ALIQUOTAS_2026, diferimento60);
        calculadora.calcularItem(suspenso, SUSPENSAO, ALIQUOTAS_2026, regular);
        calculadora.calcularItem(zonaFranca, ZONA_FRANCA, ALIQUOTAS_2026, regular);
        nota.getItens().addAll(List.of(diferido, diferidoReduzido, suspenso, zonaFranca));
        calculadora.totalizar(nota);

        String xml = assinarEValidar(builder.construir(nota, emitente("3"), destinatario("SP", "123456789012"), null, null));

        assertThat(xml)
                // 510: UF 1000 × 0,1% = 1,00 − vDif 0,60 = 0,40; CBS 9,00 − 5,40 = 3,60
                .contains("<CST>510</CST><cClassTrib>510001</cClassTrib><gIBSCBS><vBC>1000.00</vBC>")
                .contains("<gIBSUF><pIBSUF>0.10</pIBSUF><gDif><pDif>60.00</pDif><vDif>0.60</vDif></gDif><vIBSUF>0.40</vIBSUF></gIBSUF>")
                .contains("<gCBS><pCBS>0.90</pCBS><gDif><pDif>60.00</pDif><vDif>5.40</vDif></gDif><vCBS>3.60</vCBS></gCBS>")
                // 515 (redução 60%): pAliqEfet 0,04%/0,36% → UF 0,40 − 0,24 = 0,16; CBS 3,60 − 2,16 = 1,44
                .contains("<CST>515</CST><cClassTrib>515001</cClassTrib>")
                .contains("<gDif><pDif>60.00</pDif><vDif>0.24</vDif></gDif><gRed><pRedAliq>60.00</pRedAliq><pAliqEfet>0.04</pAliqEfet></gRed><vIBSUF>0.16</vIBSUF>")
                .contains("<gDif><pDif>60.00</pDif><vDif>2.16</vDif></gDif><gRed><pRedAliq>60.00</pRedAliq><pAliqEfet>0.36</pAliqEfet></gRed><vCBS>1.44</vCBS>")
                // 550: grupo principal zerado + gTribRegular (000001: UF 1,00; CBS 9,00)
                .contains("<CST>550</CST><cClassTrib>550001</cClassTrib><gIBSCBS><vBC>1000.00</vBC><gIBSUF><pIBSUF>0.00</pIBSUF><vIBSUF>0.00</vIBSUF></gIBSUF>")
                .contains("<gTribRegular><CSTReg>000</CSTReg><cClassTribReg>000001</cClassTribReg><pAliqEfetRegIBSUF>0.10</pAliqEfetRegIBSUF>"
                        + "<vTribRegIBSUF>1.00</vTribRegIBSUF><pAliqEfetRegIBSMun>0.00</pAliqEfetRegIBSMun><vTribRegIBSMun>0.00</vTribRegIBSMun>"
                        + "<pAliqEfetRegCBS>0.90</pAliqEfetRegCBS><vTribRegCBS>9.00</vTribRegCBS></gTribRegular>")
                // 200022: gRed 100% / pAliqEfet 0 + gTribRegular
                .contains("<CST>200</CST><cClassTrib>200022</cClassTrib>")
                .contains("<gRed><pRedAliq>100.00</pRedAliq><pAliqEfet>0.00</pAliqEfet></gRed><vIBSUF>0.00</vIBSUF>")
                // W03: vDif UF 0,60 + 0,24; CBS 5,40 + 2,16; vIBSUF 0,40 + 0,16; vCBS 3,60 + 1,44
                .contains("<vBCIBSCBS>4000.00</vBCIBSCBS>")
                .contains("<gIBSUF><vDif>0.84</vDif><vDevTrib>0.00</vDevTrib><vIBSUF>0.56</vIBSUF></gIBSUF>")
                .contains("<gCBS><vDif>7.56</vDif><vDevTrib>0.00</vDevTrib><vCBS>5.04</vCBS>");
    }

    @Test
    void tPagVemDaFormaDePagamentoDaVendaEPassaNoXsd() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = item(1, "3", "9.99", "0", null);
        item.setCsosn("102");
        item.setCstPis("49");
        item.setCstCofins("49");
        nota.getItens().add(item);

        String pix = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, "17"));
        String semCodigo = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null));
        String desconhecido = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, "ZZ"));

        assertThat(pix).contains("<tPag>17</tPag>").doesNotContain("<xPag>");
        assertThat(semCodigo).contains("<tPag>99</tPag>", "<xPag>");
        assertThat(desconhecido).contains("<tPag>99</tPag>", "<xPag>");
    }

    @Test
    void dataDeSaidaEVolumesVaoNoXmlEPassamNoXsd() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = item(1, "3", "9.99", "0", null);
        item.setCsosn("102");
        item.setCstPis("49");
        item.setCstCofins("49");
        nota.getItens().add(item);
        nota.setDataSaida(nota.getDataEmissao().plusSeconds(3600));
        nota.setVolumesQuantidade(3);
        nota.setVolumesEspecie("Caixa");
        nota.setPesoLiquido(new BigDecimal("10.5"));
        nota.setPesoBruto(new BigDecimal("11.25"));

        String xml = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null));

        assertThat(xml).contains("<dhSaiEnt>", "<vol><qVol>3</qVol><esp>Caixa</esp><pesoL>10.500</pesoL><pesoB>11.250</pesoB></vol>");

        nota.setDataSaida(nota.getDataEmissao().minusSeconds(60));
        assertThatThrownBy(() -> builder.construir(nota, emitente("1"), destinatario("SP", null), null, null))
                .hasMessageContaining("saída");
    }

    /** Controle negativo: sem isto, "passou no schema oficial" poderia ser um validador que aceita qualquer coisa. */
    @Test
    void schemaOficialRejeitaDocumentoAdulterado() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = item(1, "3", "9.99", "0", null);
        item.setCsosn("102");
        item.setCstPis("49");
        item.setCstCofins("49");
        nota.getItens().add(item);
        String xml = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null));

        assertThat(xml).contains("<tpAmb>2</tpAmb>");
        assertThatThrownBy(() -> validarNoSchemaOficial(xml.replace("<tpAmb>2</tpAmb>", "<tpAmb>7</tpAmb>")))
                .isInstanceOf(org.xml.sax.SAXException.class).hasMessageContaining("cvc-enumeration-valid");
    }

    @Test
    void ieDoDestinatarioVaiNoXmlComoInformadaEIsentoNaoViraContribuinte() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = item(1, "1", "10", "0", null);
        item.setCsosn("102");
        item.setCstPis("49");
        item.setCstCofins("49");
        nota.getItens().add(item);

        // A IE inválida precisa chegar à SEFAZ (cenário HML-NFE-02): o ERP não a descarta nem corrige.
        String contribuinte = assinarEValidar(
                builder.construir(nota, emitente("1"), destinatario("SP", "111111111111"), null, null));
        assertThat(contribuinte).contains("<indIEDest>1</indIEDest><IE>111111111111</IE>");

        String isento = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", "ISENTO"), null, null));
        assertThat(isento).contains("<indIEDest>9</indIEDest>", "<indFinal>1</indFinal>");
    }

    @Test
    void simplesNacionalSemIbsCbsPassaNoXsd() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = item(1, "3", "9.99", "0", null);
        item.setCsosn("102");
        item.setCstPis("49");
        item.setCstCofins("49");
        nota.getItens().add(item);

        String xml = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null));

        assertThat(xml).contains("<ICMSSN102><orig>0</orig><CSOSN>102</CSOSN></ICMSSN102>", "<CRT>1</CRT>",
                "<indFinal>1</indFinal>", "<indIEDest>9</indIEDest>", "<vNF>29.97</vNF>").doesNotContain("<IBSCBS>");
    }

    private static SimplesNacionalIbsCbs simplesNacional(boolean regimeRegular) {
        return new SimplesNacionalIbsCbs(new SimplesNacionalProperties(true, LocalDate.of(2026, 1, 1), regimeRegular, "01",
                Map.of("2202", "02"), List.of(new SimplesNacionalProperties.Vigencia(LocalDate.of(2026, 1, 1),
                        new BigDecimal("0.1234"), new BigDecimal("1.5")))));
    }

    private static final LocalDate EMISSAO = LocalDate.of(2026, 10, 25);

    private static NotaFiscalEletronicaItem itemSimples(int numero, String quantidade, String unitario, String desconto) {
        NotaFiscalEletronicaItem item = item(numero, quantidade, unitario, desconto, null);
        item.setCsosn("102");
        item.setCstPis("49");
        item.setCstCofins("49");
        return item;
    }

    @Test
    void simplesSemRegimeRegular_levaCAtivSnEGTribSnSemGIbsCbsEPassaNoXsd() throws Exception {
        SimplesNacionalIbsCbs sn = simplesNacional(false);
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem tributado = itemSimples(1, "2", "50.00", "10.00");
        NotaFiscalEletronicaItem imune = itemSimples(2, "1", "50.00", "0");
        imune.setNcm("49011000");
        sn.aplicar(tributado, INTEGRAL, "1", EMISSAO);
        sn.aplicar(imune, IMUNIDADE, "1", EMISSAO);
        nota.getItens().addAll(List.of(tributado, imune));
        calculadora.totalizar(nota);

        String xml = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null));

        // base = vProd - vDesc = 90,00
        assertThat(xml)
                .contains("<cAtivSN>02</cAtivSN>", "<cAtivSN>01</cAtivSN>")
                .contains("<IBSCBS><CST>000</CST><cClassTrib>000001</cClassTrib><gTribSN><gIBSSN><pIBSSN>0.1234</pIBSSN><vIBSSN>0.11</vIBSSN>"
                        + "</gIBSSN><gCBSSN><pCBSSN>1.50</pCBSSN><vCBSSN>1.35</vCBSSN></gCBSSN></gTribSN></IBSCBS>")
                .contains("<IBSCBS><CST>410</CST><cClassTrib>410001</cClassTrib></IBSCBS>")
                .contains("<IBSCBSTot><vBCIBSCBS>0.00</vBCIBSCBS><gTribSN><vIBSSN>0.11</vIBSSN><vCBSSN>1.35</vCBSSN></gTribSN></IBSCBSTot>")
                .doesNotContain("<gIBSCBS>", "<tpRegimeIBSCBS>");
    }

    @Test
    void simplesSublimite_levaCbsZeradaNoGrupoRegularEGTribSnSoDeCbs() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = itemSimples(1, "1", "100.00", "0");
        calculadora.calcularItem(item, INTEGRAL, ALIQUOTAS_2026);
        simplesNacional(false).aplicar(item, INTEGRAL, "2", EMISSAO);
        nota.getItens().add(item);
        calculadora.totalizar(nota);

        String xml = assinarEValidar(builder.construir(nota, emitente("2"), destinatario("SP", null), null, null));

        assertThat(xml)
                .contains("<gCBS><pCBS>0.00</pCBS><vCBS>0.00</vCBS></gCBS>")
                .contains("<gTribSN><gCBSSN><pCBSSN>1.50</pCBSSN><vCBSSN>1.50</vCBSSN></gCBSSN></gTribSN>")
                .contains("<gTribSN><vIBSSN>0.00</vIBSSN><vCBSSN>1.50</vCBSSN></gTribSN>")
                .doesNotContain("<gIBSSN>");
    }

    @Test
    void simplesComRegimeRegular_informaTpRegimeESemGTribSnEPassaNoXsd() throws Exception {
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = itemSimples(1, "1", "100.00", "0");
        calculadora.calcularItem(item, INTEGRAL, ALIQUOTAS_2026);
        simplesNacional(true).aplicar(item, INTEGRAL, "1", EMISSAO);
        nota.getItens().add(item);
        calculadora.totalizar(nota);

        String xml = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null));

        assertThat(xml)
                .contains("<CRT>1</CRT><tpRegimeIBSCBS>1</tpRegimeIBSCBS>", "<cAtivSN>02</cAtivSN>", "<gIBSCBS><vBC>100.00</vBC>")
                .doesNotContain("<gTribSN>");
    }

    private final TributacaoIcmsNfe tributacao = new TributacaoIcmsNfe();

    private static TributacaoResolvidaDTO regra(int cfop, String cst, String csosn, String aliquota, String percentualBase) {
        return new TributacaoResolvidaDTO(cfop, new TributacaoResolvidaDTO.Icms(cst, csosn, new BigDecimal(aliquota),
                percentualBase == null ? null : new BigDecimal(percentualBase), new BigDecimal("40"), "MARGEM_VALOR_AGREGADO",
                null, new BigDecimal("18"), new BigDecimal("18"), new BigDecimal("2")));
    }

    private NotaFiscalEletronicaItem itemComRegra(int numero, TributacaoIcmsNfe.Contexto contexto, TributacaoResolvidaDTO regra) {
        NotaFiscalEletronicaItem item = item(numero, "1", "100.00", "0", null);
        item.setCest("2803800");
        tributacao.aplicar(item, contexto, regra);
        return item;
    }

    @Test
    void interestadualANaoContribuinte_levaDifalEFcpEPassaNoXsd() throws Exception {
        var contexto = new TributacaoIcmsNfe.Contexto(true, true, "3", null);
        NotaFiscalEletronica nota = nota();
        NotaFiscalEletronicaItem item = itemComRegra(1, contexto, regra(6108, "CST_00", null, "12", null));
        calculadora.calcularItem(item, INTEGRAL, ALIQUOTAS_2026);
        nota.getItens().add(item);
        calculadora.totalizar(nota);

        String xml = assinarEValidar(builder.construir(nota, emitente("3"), destinatario("RJ", null), null, null));

        // vBC IBS/CBS = 100 - 12 (ICMS) - 6 (DIFAL) - 2 (FCP)
        assertThat(xml).contains("<idDest>2</idDest>", "<indFinal>1</indFinal>", "<CFOP>6108</CFOP>",
                "<ICMSUFDest><vBCUFDest>100.00</vBCUFDest><vBCFCPUFDest>100.00</vBCFCPUFDest><pFCPUFDest>2.00</pFCPUFDest>",
                "<pICMSUFDest>18.00</pICMSUFDest><pICMSInter>12.00</pICMSInter><pICMSInterPart>100.00</pICMSInterPart>",
                "<vFCPUFDest>2.00</vFCPUFDest><vICMSUFDest>6.00</vICMSUFDest><vICMSUFRemet>0.00</vICMSUFRemet>",
                "<vBCIBSCBS>80.00</vBCIBSCBS>", "<vNF>100.00</vNF>");
    }

    @Test
    void interestadualAContribuinte_comStReducaoEStComReducao_passaNoXsd() throws Exception {
        var contexto = new TributacaoIcmsNfe.Contexto(true, false, "3", null);
        NotaFiscalEletronica nota = nota();
        nota.getItens().addAll(List.of(
                itemComRegra(1, contexto, regra(6403, "CST_10", null, "12", null)),
                itemComRegra(2, contexto, regra(6102, "CST_20", null, "12", "60")),
                itemComRegra(3, contexto, regra(6403, "CST_70", null, "12", "60"))));

        String xml = assinarEValidar(builder.construir(nota, emitente("3"), destinatario("RJ", "12345678"), null, null));

        // ST item 1: 100 x 1,40 = 140 x 18% = 25,20 - 12,00 = 13,20; item 3: 25,20 - 7,20 = 18,00
        assertThat(xml).contains("<idDest>2</idDest>", "<indFinal>0</indFinal>", "<CEST>2803800</CEST>",
                "<ICMS10>", "<pMVAST>40.00</pMVAST><vBCST>140.00</vBCST><pICMSST>18.00</pICMSST><vICMSST>13.20</vICMSST>",
                "<pRedBC>40.00</pRedBC><vBC>60.00</vBC><pICMS>12.00</pICMS><vICMS>7.20</vICMS>", "<vICMSST>18.00</vICMSST>",
                "<vBC>220.00</vBC><vICMS>26.40</vICMS>", "<vBCST>280.00</vBCST><vST>31.20</vST>", "<vNF>331.20</vNF>")
                .doesNotContain("<ICMSUFDest>");
    }

    @Test
    void simplesComCreditoESt_passaNoXsd() throws Exception {
        var contexto = new TributacaoIcmsNfe.Contexto(true, false, "1", new BigDecimal("2.5"));
        NotaFiscalEletronica nota = nota();
        nota.getItens().addAll(List.of(
                itemComRegra(1, contexto, regra(6101, null, "CSOSN_101", "12", null)),
                itemComRegra(2, contexto, regra(6403, null, "CSOSN_201", "12", null)),
                itemComRegra(3, contexto, regra(6403, null, "CSOSN_202", "12", null))));
        nota.getItens().forEach(i -> {
            i.setCstPis("49");
            i.setCstCofins("49");
        });

        String xml = assinarEValidar(builder.construir(nota, emitente("1"), destinatario("RJ", "12345678"), null, null));

        assertThat(xml).contains("<ICMSSN101>", "<pCredSN>2.50</pCredSN><vCredICMSSN>2.50</vCredICMSSN>",
                "<ICMSSN201>", "<ICMSSN202>", "<vICMSST>13.20</vICMSST>", "<vST>26.40</vST>", "<vNF>326.40</vNF>")
                .contains("PERMITE O APROVEITAMENTO DO CRÉDITO DE ICMS NO VALOR DE R$ ", "ART. 23 DA LC 123/2006.");
    }

    @Test
    void simplesNacionalLevaOTextoObrigatorioNoInfCplERegimeNormalNao() throws Exception {
        NotaFiscalEletronica nota = nota();
        nota.getItens().add(itemSimples("10.00"));

        assertThat(assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null)))
                .contains("<infAdic><infCpl>DOCUMENTO EMITIDO POR ME OU EPP OPTANTE PELO SIMPLES NACIONAL. "
                        + "NÃO GERA DIREITO A CRÉDITO FISCAL DE IPI.</infCpl></infAdic>")
                .doesNotContain("APROVEITAMENTO");

        NotaFiscalEletronica normal = nota();
        normal.getItens().add(item(1, "1", "10.00", "0", "40"));
        assertThat(assinarEValidar(builder.construir(normal, emitente("3"), destinatario("SP", null), null, null)))
                .doesNotContain("<infAdic>", "<cobr>");
    }

    @Test
    void vendaAPrazoLevaFaturaEDuplicatasEPassaNoXsd() throws Exception {
        NotaFiscalEletronica nota = nota();
        nota.getItens().add(itemSimples("10.00"));
        nota.setDuplicatas(List.of(
                new DuplicataNfe("001", LocalDate.of(2026, 11, 24), new BigDecimal("5.00")),
                new DuplicataNfe("002", LocalDate.of(2026, 12, 24), new BigDecimal("5.00"))));

        assertThat(assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, "15")))
                .contains("<cobr><fat><nFat>10</nFat><vOrig>10.00</vOrig><vDesc>0.00</vDesc><vLiq>10.00</vLiq></fat>"
                        + "<dup><nDup>001</nDup><dVenc>2026-11-24</dVenc><vDup>5.00</vDup></dup>"
                        + "<dup><nDup>002</nDup><dVenc>2026-12-24</dVenc><vDup>5.00</vDup></dup></cobr>");
    }

    @Test
    void duplicatasQueNaoFechamComANotaOuVencidasAntesDaEmissaoNaoVaoNoXml() throws Exception {
        NotaFiscalEletronica nota = nota();
        nota.getItens().add(itemSimples("10.00"));
        nota.setDuplicatas(List.of(new DuplicataNfe("001", LocalDate.of(2026, 11, 24), new BigDecimal("9.00"))));
        assertThat(assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null)))
                .doesNotContain("<cobr>");

        nota.setDuplicatas(List.of(new DuplicataNfe("001", LocalDate.of(2026, 10, 1), new BigDecimal("10.00"))));
        assertThat(assinarEValidar(builder.construir(nota, emitente("1"), destinatario("SP", null), null, null)))
                .doesNotContain("<cobr>");
    }

    private static NotaFiscalEletronicaItem itemSimples(String unitario) {
        NotaFiscalEletronicaItem item = item(1, "1", unitario, "0", null);
        item.setCsosn("102");
        item.setCstPis("49");
        item.setCstCofins("49");
        return item;
    }

    @Test
    void regraIncompletaERecusadaSemInventarAliquota() {
        var naoContribuinte = new TributacaoIcmsNfe.Contexto(true, true, "3", null);
        TributacaoResolvidaDTO semInterna = new TributacaoResolvidaDTO(6108, new TributacaoResolvidaDTO.Icms(
                "CST_00", null, new BigDecimal("12"), null, null, null, null, null, null, null));

        assertThatThrownBy(() -> itemComRegra(1, naoContribuinte, semInterna)).hasMessageContaining("alíquota interna");
        assertThatThrownBy(() -> itemComRegra(1, naoContribuinte, regra(6108, "CST_00", null, "18", null)))
                .hasMessageContaining("4, 7 ou 12");
        assertThatThrownBy(() -> itemComRegra(1, naoContribuinte, regra(5102, "CST_00", null, "12", null)))
                .hasMessageContaining("CFOP 6xxx");
        assertThatThrownBy(() -> itemComRegra(1, new TributacaoIcmsNfe.Contexto(true, false, "1", null),
                regra(6101, null, "CSOSN_101", "12", null))).hasMessageContaining("crédito do Simples");
    }

    @Test
    void devolucao_eEntradaFinNFe4ComChaveReferenciadaEPassaNoXsd() throws Exception {
        String chave = "35261011222333000181550010000000101000000019";
        NotaFiscalEletronica nota = nota();
        nota.setNotaOrigemId(7L);
        nota.setChaveReferenciada(chave);
        NotaFiscalEletronicaItem item = item(1, "1", "100.00", "0", "00");
        item.setCfop("1202");
        item.setAliquotaIcms(new BigDecimal("18"));
        item.setValorBaseIcms(new BigDecimal("100"));
        item.setValorIcms(new BigDecimal("18"));
        nota.getItens().add(item);

        String xml = assinarEValidar(builder.construir(nota, emitente("3"), destinatario("SP", null), null, "90"));

        assertThat(xml).contains("<tpNF>0</tpNF>", "<finNFe>4</finNFe>", "<NFref><refNFe>" + chave + "</refNFe></NFref>",
                "<CFOP>1202</CFOP>", "<tPag>90</tPag>", "<vPag>0.00</vPag>");
    }

    @Test
    void operacaoInterestadualComItensDeVendaInternaERecusada() {
        NotaFiscalEletronica nota = nota();
        nota.getItens().add(item(1, "1", "10.00", "0", "40"));

        assertThatThrownBy(() -> builder.construir(nota, emitente("3"), destinatario("RJ", null), null, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("RJ");
    }

    @Test
    void cstDeIcmsComSubstituicaoTributariaERecusado() {
        NotaFiscalEletronica nota = nota();
        nota.getItens().add(item(1, "1", "10.00", "0", "10"));

        assertThatThrownBy(() -> builder.construir(nota, emitente("3"), destinatario("SP", null), null, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("CST de ICMS 10");
    }

    @Test
    void codigoNumericoEDeterministicoENuncaIgualAoNumero() {
        NotaFiscalEletronica nota = nota();
        assertThat(NfeDocumentoBuilder.codigoNumerico(nota)).hasSize(8).isEqualTo(NfeDocumentoBuilder.codigoNumerico(nota));

        nota.setNumero(Long.parseLong(NfeDocumentoBuilder.codigoNumerico(nota)));
        assertThat(NfeDocumentoBuilder.codigoNumerico(nota)).isNotEqualTo(String.format("%08d", nota.getNumero()));
    }

    /** Mesmos passos de {@code WSLoteEnvio#getLoteAssinado} (chave + DV, assinatura) e da validação de {@link SefazEmissorNfe}. */
    private static String assinarEValidar(NFNota nfNota) throws Exception {
        NFGeraChave geraChave = new NFGeraChave(nfNota);
        nfNota.getInfo().getIdentificacao().setDigitoVerificador(geraChave.getDV());
        nfNota.getInfo().setIdentificador(geraChave.getChaveAcesso());
        NFLoteEnvio lote = new NFLoteEnvio();
        lote.setIdLote("1");
        lote.setVersao("4.00");
        lote.setIndicadorProcessamento(NFLoteIndicadorProcessamento.PROCESSAMENTO_SINCRONO);
        lote.setNotas(List.of(nfNota));
        String assinado = new DFAssinaturaDigital(config).assinarDocumento(lote.toString());
        assertThat(DFXMLValidador.validaLote400(assinado)).isTrue();
        validarNoSchemaOficial(assinado);
        return assinado;
    }

    /** Schema em vigor (Pacote de Liberação 010i, NT 2025.002 v1.60/v1.61) — a biblioteca só empacota até o 010h. */
    private static final String SCHEMA_OFICIAL = "/schemas/oficial/PL_010i_v1.03/NFe/nfe_v4.00.xsd";

    /** Valida a {@code <NFe>} assinada (sem o envelope do lote) contra o XSD oficial copiado do Portal Nacional da NF-e. */
    private static void validarNoSchemaOficial(String xmlLote) throws Exception {
        DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
        fabrica.setNamespaceAware(true);
        fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        Document documento = fabrica.newDocumentBuilder().parse(new InputSource(new StringReader(xmlLote)));
        Element nfe = (Element) documento.getElementsByTagNameNS("http://www.portalfiscal.inf.br/nfe", "NFe").item(0);
        assertThat(nfe).as("elemento NFe no lote").isNotNull();
        SchemaFactory schemas = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
        schemas.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "file,jar");
        Validator validador = schemas.newSchema(NfeDocumentoBuilderTest.class.getResource(SCHEMA_OFICIAL)).newValidator();
        validador.validate(new DOMSource(nfe));
    }

    private static NotaFiscalEletronicaItem item(int numero, String quantidade, String unitario, String desconto, String cstIcms) {
        BigDecimal bruto = new BigDecimal(quantidade).multiply(new BigDecimal(unitario));
        return NotaFiscalEletronicaItem.builder()
                .numeroItem(numero).produtoId((long) numero).descricao("Produto " + numero).ncm("22021000").gtin("7891234567895")
                .unidade("UN").quantidade(new BigDecimal(quantidade)).valorUnitario(new BigDecimal(unitario))
                .valorDesconto(new BigDecimal(desconto)).valorTotal(bruto.subtract(new BigDecimal(desconto)))
                .cstIcms(cstIcms).cstPis("01").cstCofins("01")
                .build();
    }

    private static NotaFiscalEletronica nota() {
        NotaFiscalEletronica nota = NotaFiscalEletronica.builder().empresaId(1L).serie("1").numero(10L)
                .ambiente(AmbienteFiscal.HOMOLOGACAO).build();
        nota.setId(42L);
        nota.setDataEmissao(Instant.parse("2026-10-25T15:00:00Z"));
        return nota;
    }

    private static EmpresaFiscalDTO emitente(String crt) {
        return new EmpresaFiscalDTO(1L, "Cactus Digital Ltda", "Cactus", "11222333000181", "111222333444", crt,
                "1133334444", "Rua das Flores", "100", null, "Centro", "01001000", "Sao Paulo", "SP", 3550308, 35);
    }

    private static ClienteFiscalDTO destinatario(String uf, String inscricaoEstadual) {
        EnderecoClienteDTO endereco = new EnderecoClienteDTO("Av. Paulista", "1000", "Sala 1", "Bela Vista", "01310100",
                "Sao Paulo", uf, "SP".equals(uf) ? 3550308 : 3304557, "SP".equals(uf) ? 35 : 33);
        return new ClienteFiscalDTO(2L, "Cliente Real Ltda", "JURIDICA", "11444777000161", inscricaoEstadual,
                "compras@cliente.com.br", List.of(endereco), null);
    }
}
