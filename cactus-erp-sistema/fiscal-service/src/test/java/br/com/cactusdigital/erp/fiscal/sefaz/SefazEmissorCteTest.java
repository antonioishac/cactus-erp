package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.entity.CteDuplicata;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EnderecoClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.CteComponente;
import br.com.cactusdigital.erp.fiscal.entity.CteDocumentoTransportado;
import br.com.cactusdigital.erp.fiscal.entity.TipoDocumentoTransportado;
import br.com.cactusdigital.erp.fiscal.entity.TipoTomadorCte;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.cte400.classes.evento.CTeEventoRetorno;
import com.fincatto.documentofiscal.cte400.classes.evento.CTeInfoEventoRetorno;
import com.fincatto.documentofiscal.cte400.classes.envio.CTeEnvioRetorno;
import com.fincatto.documentofiscal.cte400.classes.envio.CTeEnvioRetornoDados;
import com.fincatto.documentofiscal.cte400.classes.envio.CTeProtocolo;
import com.fincatto.documentofiscal.cte400.classes.envio.CTeProtocoloInfo;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNota;
import com.fincatto.documentofiscal.cte400.classes.nota.consulta.CTeNotaConsultaRetorno;
import com.fincatto.documentofiscal.cte400.webservices.WSFacade;
import com.fincatto.documentofiscal.utils.DFAssinaturaDigital;
import com.fincatto.documentofiscal.validadores.DFXMLValidador;
import java.math.BigDecimal;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * CT-e direto na SEFAZ (A3-06) com o {@link WSFacade} da biblioteca mockado: sem certificado real e sem rede. Cobre a
 * montagem (regime normal e Simples), o XSD do documento assinado, o cStat e a tradução das falhas.
 */
class SefazEmissorCteTest {

    private static CactusCTeConfig config;

    private final NfeConfigFactory configFactory = mock(NfeConfigFactory.class);
    private final WSFacade facade = mock(WSFacade.class);
    private final CteDocumentoBuilder builder = new CteDocumentoBuilder(new CteSimplesNacionalProperties(null, null),
            new FiscalProperties(false, null, null, new FiscalProperties.ResponsavelTecnico("11222333000181", "Suporte", "fiscal@exemplo.com.br", "11999990000")));
    private SefazEmissorCte emissor;

    private final EmpresaConfiguracaoFiscalDTO configuracao = new EmpresaConfiguracaoFiscalDTO(1L, "A1", "teste", "HOMOLOGACAO",
            "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
    private final ClienteFiscalDTO destinatario = new ClienteFiscalDTO(2L, "CLIENTE DE TESTE LTDA", "JURIDICA", "99.888.777/0001-66",
            "ISENTO", null, List.of(new EnderecoClienteDTO("Av Cliente", "50", null, "Centro", "13000-000", "Campinas", "SP", 3509502, 35)), null);
    private final ClienteFiscalDTO transportadora = new ClienteFiscalDTO(3L, "TRANSPORTADORA", "JURIDICA", "55555555000155",
            null, null, List.of(), "12345678");

    @BeforeAll
    static void certificadoDeTeste() throws Exception {
        KeyStore keyStore = CertificadoDeTeste.gerar("teste", "EMPRESA TESTE:11222333000181");
        var certificado = new CertificadoDigitalProvider.CertificadoA1(keyStore, CertificadoDeTeste.SENHA, "teste", (X509Certificate) keyStore.getCertificate("teste"));
        config = new CactusCTeConfig(DFUnidadeFederativa.SP, DFAmbiente.HOMOLOGACAO, certificado,
                new CadeiaCertificadosProvider.CadeiaCertificados(null, ""));
    }

    @BeforeEach
    void preparar() throws Exception {
        when(configFactory.criarCte(any(), any(), any())).thenReturn(config);
        emissor = spy(new SefazEmissorCte(configFactory, builder));
        doReturn(facade).when(emissor).criarFacade(any());
    }

    private static EmpresaFiscalDTO emitente(String crt) {
        return new EmpresaFiscalDTO(1L, "EMPRESA DE TESTE LTDA", "TESTE", "11.222.333/0001-81", "110042490114", crt,
                "(11) 3333-4444", "Rua Teste", "100", null, "Centro", "01000-000", "Sao Paulo", "SP", 3550308, 35);
    }

    @Test
    void regimeNormalMontaIcms00ComChaveDe44Digitos() {
        CTeNota nota = builder.construir(cte("00", "18.00"), emitente("3"), destinatario, transportadora);

        assertThat(nota.getCteNotaInfo().getChaveAcesso()).hasSize(44).startsWith("3526").contains("11222333000181" + "57" + "001" + "000000009");
        String xml = nota.toString();
        assertThat(xml).contains("<ICMS00>").contains("<CST>00</CST>").contains("<pICMS>18.00</pICMS>")
                .contains("<vTPrest>100.00</vTPrest>").contains("<vTotDFe>100.00</vTotDFe>").contains("<xNome>Pedagio</xNome>").contains("<RNTRC>12345678</RNTRC>")
                .contains("<toma>3</toma>").contains("<indIEToma>9</indIEToma>").contains("<CFOP>5357</CFOP>").contains("<cMunFim>3509502</cMunFim>")
                .contains("<tpMed>PESO BRUTO</tpMed>").contains("<proPred>Autopecas</proPred>");
    }

    @Test
    void emHomologacaoRemetenteEDestinatarioLevamONomeExigidoPelaSefaz() {
        var info = builder.construir(cte(null, null), emitente("1"), destinatario, transportadora).getCteNotaInfo();

        assertThat(info.getRemetente().getRazaoSocial()).isEqualTo(CteDocumentoBuilder.NOME_HOMOLOGACAO);
        assertThat(info.getDestinatario().getRazaoSocial()).isEqualTo(CteDocumentoBuilder.NOME_HOMOLOGACAO);
        assertThat(info.getEmitente().getRazaoSocial()).isEqualTo("EMPRESA DE TESTE LTDA");
    }

    @Test
    void simplesNacionalMontaIcmssn() {
        String xml = builder.construir(cte(null, null), emitente("1"), destinatario, transportadora).toString();

        assertThat(xml).contains("<ICMSSN>").contains("<indSN>1</indSN>").doesNotContain("<ICMS00>");
    }

    @Test
    void semCstEAliquotaViraIcms45Isenta() {
        String xml = builder.construir(cte(null, null), emitente("3"), destinatario, transportadora).toString();

        assertThat(xml).contains("<ICMS45>").contains("<CST>40</CST>");
    }

    @Test
    void cstNaoSuportadoEhRecusadoComMensagem() {
        assertThatThrownBy(() -> builder.construir(cte("20", "12.00"), emitente("3"), destinatario, transportadora))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA));
    }

    @Test
    void documentoAssinadoPassaNoXsdDoCteRegimeNormalESimples() throws Exception {
        for (EmpresaFiscalDTO emit : List.of(emitente("3"), emitente("1"))) {
            boolean normal = "3".equals(emit.crt());
            CTeNota nota = builder.construir(cte(normal ? "00" : null, normal ? "18.00" : null), emit, destinatario, transportadora);
            String assinado = new DFAssinaturaDigital(config).assinarDocumento(nota.toString(), "infCte");
            assertThat(DFXMLValidador.validaNotaCte400(assinado)).as("CRT " + emit.crt()).isTrue();
        }
    }

    @Test
    void documentoTransmitidoLevaQrCodeDeSaoPauloEPassaNoXsd() throws Exception {
        CTeNota nota = builder.construir(cte(null, null), emitente("1"), destinatario, transportadora);
        SefazEmissorCte.qrCode(nota, config);

        String chave = nota.getCteNotaInfo().getChaveAcesso();
        assertThat(nota.getInfoSuplementares().getQrCode())
                .isEqualTo("https://homologacao.nfe.fazenda.sp.gov.br/CTeConsulta/qrCode?chCTe=" + chave + "&tpAmb=2");
        String assinado = new DFAssinaturaDigital(config).assinarDocumento(nota.toString(), "infCte");
        assertThat(assinado).contains("<infCTeSupl><qrCodCTe>").containsSubsequence("</infCte>", "<infCTeSupl>", "<Signature");
        assertThat(DFXMLValidador.validaNotaCte400(assinado)).isTrue();
    }

    @Test
    void simplesNacionalLevaGTribSnSemGIbsCbsEMeiNaoLevaNada() {
        String crt1 = builder.construir(cte(null, null), emitente("1"), destinatario, transportadora).toString();
        assertThat(crt1).contains("<cClassTrib>000001</cClassTrib>").contains("<gTribSN>").contains("<gIBSSN>").contains("<gCBSSN>")
                .doesNotContain("<gIBSCBS>");
        assertThat(builder.construir(cte(null, null), emitente("2"), destinatario, transportadora).toString())
                .contains("<gCBSSN>").doesNotContain("<gIBSSN>");
        assertThat(builder.construir(cte(null, null), emitente("4"), destinatario, transportadora).toString()).doesNotContain("<IBSCBS>");
    }

    @Test
    void producaoSemAliquotaDoSimplesEhRecusada() {
        CteCabecalho cte = cte(null, null);
        cte.setAmbiente(AmbienteFiscal.PRODUCAO);

        assertThatThrownBy(() -> builder.construir(cte, emitente("1"), destinatario, transportadora))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA));
    }

    @Test
    void tomadorIsentoEmUfQueAceitaLevaOLiteralIsentoECfopInterestadual() throws Exception {
        var parana = new ClienteFiscalDTO(2L, "CLIENTE DE TESTE LTDA", "JURIDICA", "99.888.777/0001-66", "ISENTO", null,
                List.of(new EnderecoClienteDTO("Av Cliente", "50", null, "Centro", "80000-000", "Curitiba", "PR", 4106902, 41)), null);

        CTeNota nota = builder.construir(cte("00", "12.00"), emitente("3"), parana, transportadora);

        assertThat(nota.toString()).contains("<indIEToma>2</indIEToma>").contains("<IE>ISENTO</IE>").contains("<CFOP>6353</CFOP>");
        assertThat(DFXMLValidador.validaNotaCte400(new DFAssinaturaDigital(config).assinarDocumento(nota.toString(), "infCte"))).isTrue();
    }

    private final ClienteFiscalDTO consumidorPr = new ClienteFiscalDTO(2L, "CONSUMIDOR", "FISICA", "11144477735", null, null,
            List.of(new EnderecoClienteDTO("Av Cliente", "50", null, "Centro", "80000-000", "Curitiba", "PR", 4106902, 41)), null);

    @Test
    void regimeNormalLevaIbsCbsComBaseSemOIcms() throws Exception {
        String xml = builder.construir(cte("00", "18.00"), emitente("3"), destinatario, transportadora).toString();

        // base 100,00 - ICMS 18,00 = 82,00; IBS 0,1% = 0,08; CBS 0,9% = 0,74; em 2026 o total não soma
        assertThat(xml).contains("<gIBSCBS><vBC>82.00</vBC>").contains("<vIBSUF>0.08</vIBSUF>").contains("<vIBS>0.08</vIBS>")
                .contains("<vCBS>0.74</vCBS>").contains("<vTotDFe>100.00</vTotDFe>").doesNotContain("<gTribSN>");
        assertThat(DFXMLValidador.validaNotaCte400(new DFAssinaturaDigital(config).assinarDocumento(xml, "infCte"))).isTrue();
    }

    @Test
    void a2027OTotalDoDfeSomaIbsECbs() {
        CteCabecalho cte = cte("00", "18.00");
        cte.setDataEmissao(Instant.parse("2027-01-10T15:00:00Z"));

        assertThat(builder.construir(cte, emitente("3"), destinatario, transportadora).toString())
                .contains("<vTotDFe>100.82</vTotDFe>");
    }

    @Test
    void difalInterestadualANaoContribuinteLevaIcmsUfFim() throws Exception {
        CteCabecalho cte = cte("00", "12.00");
        cte.setValorIcms(new BigDecimal("12.00"));
        cte.setAliquotaInternaUfFim(new BigDecimal("19.50"));
        cte.setPercentualFcpUfFim(new BigDecimal("2"));

        String xml = builder.construir(cte, emitente("3"), consumidorPr, transportadora).toString();

        // 100 x (19,5 - 12) = 7,50; FCP 2,00; base IBS/CBS = 100 - 12 - 7,50 - 2 = 78,50
        assertThat(xml).contains("<ICMSUFFim><vBCUFFim>100.00</vBCUFFim>").contains("<pICMSUFFim>19.50</pICMSUFFim>")
                .contains("<pICMSInter>12.00</pICMSInter>").contains("<vFCPUFFim>2.00</vFCPUFFim>")
                .contains("<vICMSUFFim>7.50</vICMSUFFim>").contains("<vICMSUFIni>0.00</vICMSUFIni>")
                .contains("<vBC>78.50</vBC>").contains("<CFOP>6357</CFOP>");
        assertThat(DFXMLValidador.validaNotaCte400(new DFAssinaturaDigital(config).assinarDocumento(xml, "infCte"))).isTrue();
    }

    @Test
    void difalSemAliquotaInternaOuFcpEhRecusadoESimplesNaoRecolhe() {
        assertThatThrownBy(() -> builder.construir(cte("00", "12.00"), emitente("3"), consumidorPr, transportadora))
                .hasMessageContaining("alíquota interna");
        CteCabecalho semFcp = cte("00", "12.00");
        semFcp.setAliquotaInternaUfFim(new BigDecimal("19.50"));
        assertThatThrownBy(() -> builder.construir(semFcp, emitente("3"), consumidorPr, transportadora))
                .hasMessageContaining("FCP");
        assertThat(builder.construir(cte(null, null), emitente("1"), consumidorPr, transportadora).toString())
                .doesNotContain("<ICMSUFFim>");
    }

    @Test
    void semRntrcOuSemPesoEhRecusadoComMensagem() {
        var semRntrc = new ClienteFiscalDTO(3L, "TRANSPORTADORA", "JURIDICA", "55555555000155", null, null, List.of(), null);
        assertThatThrownBy(() -> builder.construir(cte(null, null), emitente("1"), destinatario, semRntrc)).hasMessageContaining("RNTRC");

        CteCabecalho semPeso = cte(null, null);
        semPeso.setPesoBruto(null);
        semPeso.setQuantidadeVolume(null);
        assertThatThrownBy(() -> builder.construir(semPeso, emitente("1"), destinatario, transportadora)).hasMessageContaining("peso");
    }

    @Test
    void autorizadoPorCStat100ComProtocolo() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenAnswer(i -> envio("100", "Autorizado o uso do CT-e", "135260000000001"));

        RetornoCte retorno = emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM);

        assertThat(retorno.resultado()).isEqualTo(RetornoCte.Resultado.AUTORIZADO);
        assertThat(retorno.protocolo()).isEqualTo("135260000000001");
        assertThat(retorno.chaveAcesso()).hasSize(44);
    }

    @Test
    void outroCStatEhRejeicao() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenAnswer(i -> envio("539", "Rejeicao: duplicidade com diferenca na chave", null));

        RetornoCte retorno = emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM);

        assertThat(retorno.resultado()).isEqualTo(RetornoCte.Resultado.REJEITADO);
        assertThat(retorno.codigoStatus()).isEqualTo("539");
    }

    @Test
    void duplicidade204ReconciliaPelaConsulta() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenAnswer(i -> envio("204", "Duplicidade de CT-e", "1"));
        CTeProtocoloInfo info = mock(CTeProtocoloInfo.class);
        when(info.getStatus()).thenReturn("100");
        when(info.getMotivo()).thenReturn("Autorizado");
        when(info.getNumeroProtocolo()).thenReturn("135260000000009");
        CTeProtocolo protocolo = mock(CTeProtocolo.class);
        when(protocolo.getInfo()).thenReturn(info);
        CTeNotaConsultaRetorno consulta = mock(CTeNotaConsultaRetorno.class);
        when(consulta.getProtocolo()).thenReturn(protocolo);
        when(facade.consultaNota(any())).thenReturn(consulta);

        RetornoCte retorno = emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM);

        assertThat(retorno.resultado()).isEqualTo(RetornoCte.Resultado.AUTORIZADO);
        assertThat(retorno.protocolo()).isEqualTo("135260000000009");
    }

    @Test
    void semRespostaViraFalhaDeComunicacao() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenThrow(new java.net.SocketTimeoutException("timeout"));

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM))
                .isInstanceOf(FalhaComunicacaoSefazException.class);
    }

    @Test
    void erroDeXsdViraDocumentoInvalido() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenThrow(new org.xml.sax.SAXException("cvc-complex-type"));

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO));
    }

    @Test
    void travaDaConfigFactoryRecusaAntesDeQualquerFacade() throws Exception {
        when(configFactory.criarCte(any(), any(), any())).thenThrow(new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        verify(emissor, never()).criarFacade(any());
    }

    @Test
    void falhaAoPrepararCertificadoViraCertificadoInvalido() throws Exception {
        doThrow(new java.security.KeyStoreException("sem chave")).when(emissor).criarFacade(any());

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_INVALIDO));
    }

    @Test
    void infDocComNfePorChaveEComOutrosDocumentosPassamNoXsd() throws Exception {
        CteCabecalho comNfe = cte("00", "18.00");
        CTeNota nota = builder.construir(comNfe, emitente("3"), destinatario, transportadora);
        assertThat(nota.toString()).contains("<infDoc>").contains("<infNFe>").contains("<chave>35261011222333000181550010000000011000000015</chave>");
        assertThat(DFXMLValidador.validaNotaCte400(new DFAssinaturaDigital(config).assinarDocumento(nota.toString(), "infCte"))).isTrue();

        CteCabecalho comOutros = cte("00", "18.00");
        comOutros.getDocumentos().clear();
        comOutros.getDocumentos().add(CteDocumentoTransportado.builder().cteCabecalho(comOutros).tipo(TipoDocumentoTransportado.OUTROS)
                .tipoDocumento("99").descricao("Romaneio").numero("123").valor(new BigDecimal("50.5")).build());
        String xml = builder.construir(comOutros, emitente("3"), destinatario, transportadora).toString();
        assertThat(xml).contains("<infOutros>").contains("<tpDoc>99</tpDoc>").contains("<descOutros>Romaneio</descOutros>").contains("<vDocFisc>50.50</vDocFisc>");
        assertThat(DFXMLValidador.validaNotaCte400(new DFAssinaturaDigital(config).assinarDocumento(xml, "infCte"))).isTrue();
    }

    @Test
    void misturarNfeEOutrosDocumentosEhRecusado() {
        CteCabecalho cte = cte("00", "18.00");
        cte.getDocumentos().add(CteDocumentoTransportado.builder().cteCabecalho(cte).tipo(TipoDocumentoTransportado.OUTROS)
                .tipoDocumento("99").descricao("Romaneio").build());

        assertThatThrownBy(() -> builder.construir(cte, emitente("3"), destinatario, transportadora))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO));
    }

    @Test
    void cteSemDocumentosTransportadosEhRecusadoAntesDeEnviar() throws Exception {
        CteCabecalho cte = cte("00", "18.00");
        cte.getDocumentos().clear();

        assertThatThrownBy(() -> emissor.autorizar(cte, emitente("3"), destinatario, transportadora, configuracao, ParticipantesCte.NENHUM))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CTE_SEM_DOCUMENTOS));
        verify(emissor, never()).criarFacade(any());
    }

    @Test
    void documentoOutrosTipo99SemDescricaoEhRecusado() {
        CteCabecalho cte = cte("00", "18.00");
        cte.getDocumentos().add(CteDocumentoTransportado.builder().cteCabecalho(cte).tipo(TipoDocumentoTransportado.OUTROS).tipoDocumento("99").build());

        assertThatThrownBy(() -> builder.construir(cte, emitente("3"), destinatario, transportadora))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO));
    }

    @Test
    void cancelamentoRegistradoPorCStat135() throws Exception {
        CteCabecalho cte = cte("00", "18.00");
        cte.setChaveAcesso("35261011222333000181570010000000091000000099");
        cte.setProtocoloAutorizacao("135260000000001");
        cte.setJustificativaCancelamento("Cancelamento de teste em homologacao");
        when(facade.cancelaNota(any(), any(), any())).thenReturn(eventoRetorno(135, "Evento registrado e vinculado a CT-e", "135260000000077"));

        RetornoEventoSefaz retorno = emissor.cancelar(cte, emitente("3"), configuracao);

        assertThat(retorno.homologado()).isTrue();
        assertThat(retorno.protocolo()).isEqualTo("135260000000077");
        verify(facade).cancelaNota("35261011222333000181570010000000091000000099", "135260000000001", "Cancelamento de teste em homologacao");
    }

    @Test
    void cancelamentoComOutroCStatNaoEhHomologado() throws Exception {
        when(facade.cancelaNota(any(), any(), any())).thenReturn(eventoRetorno(494, "Rejeicao: chave de acesso inexistente", null));

        RetornoEventoSefaz retorno = emissor.cancelar(cte("00", "18.00"), emitente("3"), configuracao);

        assertThat(retorno.homologado()).isFalse();
        assertThat(retorno.codigoStatus()).isEqualTo("494");
    }

    @Test
    void cancelamentoSemRespostaViraFalhaDeComunicacao() throws Exception {
        when(facade.cancelaNota(any(), any(), any())).thenThrow(new java.net.SocketTimeoutException("timeout"));

        assertThatThrownBy(() -> emissor.cancelar(cte("00", "18.00"), emitente("3"), configuracao))
                .isInstanceOf(FalhaComunicacaoSefazException.class);
    }

    @Test
    void cancelamentoPassaPelaTravaSomenteHomologacao() throws Exception {
        when(configFactory.criarCte(any(), any(), any())).thenThrow(new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));

        assertThatThrownBy(() -> emissor.cancelar(cte("00", "18.00"), emitente("3"), configuracao))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        verify(emissor, never()).criarFacade(any());
    }

    private static ClienteFiscalDTO parte(long id, String documento, String municipio, String uf, int ibge) {
        return new ClienteFiscalDTO(id, "PARTE " + id + " LTDA", "JURIDICA", documento, "ISENTO", null,
                List.of(new EnderecoClienteDTO("Rua " + id, "1", null, "Centro", "13000-000", municipio, uf, ibge, 35)), null);
    }

    private CteCabecalho cteComPartes(TipoTomadorCte tomador) {
        CteCabecalho cte = cte("00", "18.00");
        cte.setTomador(tomador);
        cte.setExpedidorClienteId(10L);
        cte.setRecebedorClienteId(11L);
        if (tomador == TipoTomadorCte.OUTROS) {
            cte.setTomadorClienteId(12L);
        }
        return cte;
    }

    private final ParticipantesCte participantes = new ParticipantesCte(parte(10, "11111111000111", "Santos", "SP", 3548500),
            parte(11, "22222222000122", "Sorocaba", "SP", 3552205), parte(12, "33333333000133", "Campinas", "SP", 3509502));

    @Test
    void expedidorRecebedorTomadoresECobrancaPassamNoXsd() throws Exception {
        for (TipoTomadorCte tomador : TipoTomadorCte.values()) {
            CteCabecalho cte = cteComPartes(tomador);
            cte.setFaturaNumero("F1");
            cte.setFaturaValorOriginal(new BigDecimal("100.00"));
            cte.getDuplicatas().add(CteDuplicata.builder().cteCabecalho(cte).numero("001")
                    .dataVencimento(java.time.LocalDate.of(2026, 11, 24)).valor(new BigDecimal("100.00")).build());

            String xml = builder.construir(cte, emitente("3"), destinatario, transportadora, participantes).toString();

            assertThat(xml).contains("<exped>").contains("<receb>").contains("<cMunIni>3548500</cMunIni>")
                    .contains("<cMunFim>3552205</cMunFim>").contains("<nFat>F1</nFat>").contains("<vLiq>100.00</vLiq>")
                    .contains("<dVenc>2026-11-24</dVenc>").contains("<toma>" + tomador.codigo() + "</toma>")
                    .contains(tomador == TipoTomadorCte.OUTROS ? "<toma4>" : "<toma3>");
            assertThat(DFXMLValidador.validaNotaCte400(new DFAssinaturaDigital(config).assinarDocumento(xml, "infCte")))
                    .as(tomador.name()).isTrue();
        }
    }

    @Test
    void participanteSemEnderecoEhRecusado() {
        var semEndereco = new ClienteFiscalDTO(10L, "X", "JURIDICA", "11111111000111", null, null, List.of(), null);

        assertThatThrownBy(() -> builder.construir(cteComPartes(TipoTomadorCte.EXPEDIDOR), emitente("3"), destinatario,
                transportadora, new ParticipantesCte(semEndereco, participantes.recebedor(), null)))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CTE_PARTICIPANTE_INVALIDO));
    }

    private static CTeEventoRetorno eventoRetorno(int status, String motivo, String protocolo) {
        CTeInfoEventoRetorno info = new CTeInfoEventoRetorno();
        info.setCodigoStatus(status);
        info.setMotivo(motivo);
        info.setNumeroProtocolo(protocolo);
        CTeEventoRetorno retorno = new CTeEventoRetorno();
        retorno.setInfoEventoRetorno(info);
        return retorno;
    }

    private static CTeEnvioRetornoDados envio(String status, String motivo, String numeroProtocolo) {
        CTeEnvioRetorno retorno = mock(CTeEnvioRetorno.class);
        when(retorno.getStatus()).thenReturn(status);
        when(retorno.getMotivo()).thenReturn(motivo);
        if (numeroProtocolo != null) {
            CTeProtocoloInfo info = mock(CTeProtocoloInfo.class);
            when(info.getStatus()).thenReturn(status);
            when(info.getMotivo()).thenReturn(motivo);
            when(info.getNumeroProtocolo()).thenReturn(numeroProtocolo);
            CTeProtocolo protocolo = mock(CTeProtocolo.class);
            when(protocolo.getInfo()).thenReturn(info);
            when(retorno.getProtocolo()).thenReturn(protocolo);
        }
        CTeEnvioRetornoDados dados = mock(CTeEnvioRetornoDados.class);
        when(dados.getRetorno()).thenReturn(retorno);
        return dados;
    }

    private CteCabecalho cte(String cst, String aliquota) {
        BigDecimal pIcms = aliquota == null ? null : new BigDecimal(aliquota);
        CteCabecalho cte = CteCabecalho.builder()
                .vendaId(1L).empresaId(1L).clienteId(2L).transportadoraId(3L)
                .serie("1").numero(9L).ambiente(AmbienteFiscal.HOMOLOGACAO).tomador(TipoTomadorCte.DESTINATARIO)
                .produtoPredominante("Autopecas").pesoBruto(new BigDecimal("45.5")).quantidadeVolume(new BigDecimal("3"))
                .valorTotalServico(new BigDecimal("100.00")).valorReceber(new BigDecimal("100.00")).valorTotalCarga(new BigDecimal("2500.00"))
                .cst(cst).aliquotaIcms(pIcms)
                .baseCalculoIcms(pIcms == null ? null : new BigDecimal("100.00"))
                .valorIcms(pIcms == null ? null : new BigDecimal("18.000000"))
                .dataEmissao(Instant.parse("2026-10-24T15:00:00Z"))
                .build();
        cte.setId(5L);
        cte.setAliquotasIbsCbs(new br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO(
                2026, new BigDecimal("0.1"), BigDecimal.ZERO, new BigDecimal("0.9")));
        cte.getComponentes().add(CteComponente.builder().cteCabecalho(cte).nome("Pedagio").valor(new BigDecimal("10.00")).build());
        cte.getDocumentos().add(CteDocumentoTransportado.builder().cteCabecalho(cte).tipo(TipoDocumentoTransportado.NFE)
                .chaveNfe("35261011222333000181550010000000011000000015").build());
        return cte;
    }
}
