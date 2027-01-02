package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.MdfeDocumentoVinculado;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.mdfe3.MDFeConfig;
import com.fincatto.documentofiscal.mdfe3.classes.MDFProtocolo;
import com.fincatto.documentofiscal.mdfe3.classes.MDFProtocoloInfo;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFe;
import com.fincatto.documentofiscal.mdfe3.classes.nota.consulta.MDFeNotaConsultaRetorno;
import com.fincatto.documentofiscal.mdfe3.classes.nota.envio.MDFEnvioRetorno;
import com.fincatto.documentofiscal.mdfe3.classes.nota.envio.MDFEnvioRetornoDados;
import com.fincatto.documentofiscal.mdfe3.classes.nota.evento.MDFeInfoEventoRetorno;
import com.fincatto.documentofiscal.mdfe3.classes.nota.evento.MDFeRetorno;
import com.fincatto.documentofiscal.mdfe3.webservices.WSFacade;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * MDF-e direto na SEFAZ (A3-06) com o {@link WSFacade} da biblioteca substituído por mock: sem certificado real e sem
 * rede. Cobre a montagem do documento (chave de 44 dígitos, totais, CT-e por município), a interpretação do cStat e a
 * tradução das falhas.
 */
class SefazEmissorMdfeTest {

    private static final String CHAVE_CTE = "35261011222333000181570010000000011000000012";

    private static final String CHAVE_NFE = "35261011222333000181550010000000011000000015";

    private static CactusMDFeConfig config;

    private final NfeConfigFactory configFactory = mock(NfeConfigFactory.class);
    private final WSFacade facade = mock(WSFacade.class);
    private final FiscalProperties properties = new FiscalProperties(false, null, null,
            new FiscalProperties.ResponsavelTecnico("11222333000181", "Suporte", "fiscal@cactus.com.br", "11999990000"));
    private SefazEmissorMdfe emissor;

    private final EmpresaFiscalDTO emitente = new EmpresaFiscalDTO(1L, "EMPRESA DE TESTE LTDA", "TESTE", "11.222.333/0001-81", "110042490114", "3",
            "(11) 3333-4444", "Rua Teste", "100", null, "Centro", "01000-000", "Sao Paulo", "SP", 3550308, 35);
    private final EmpresaConfiguracaoFiscalDTO configuracao = new EmpresaConfiguracaoFiscalDTO(1L, "A1", "teste", "HOMOLOGACAO",
            "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);

    @BeforeAll
    static void certificadoDeTeste(@TempDir Path pasta) throws Exception {
        KeyStore keyStore = CertificadoDeTeste.gerar("teste", "EMPRESA TESTE:11222333000181");
        var certificado = new CertificadoDigitalProvider.CertificadoA1(keyStore, CertificadoDeTeste.SENHA, "teste", (X509Certificate) keyStore.getCertificate("teste"));
        config = new CactusMDFeConfig(DFUnidadeFederativa.SP, DFAmbiente.HOMOLOGACAO, certificado,
                new CadeiaCertificadosProvider.CadeiaCertificados(null, ""));
    }

    @BeforeEach
    void preparar() throws Exception {
        when(configFactory.criarMdfe(any(), any(), any())).thenReturn(config);
        emissor = spy(new SefazEmissorMdfe(configFactory, new MdfeDocumentoBuilder(properties)));
        doReturn(facade).when(emissor).criarFacade(any());
    }

    @Test
    void montaDocumentoComChaveDe44DigitosTotaisECtePorMunicipio() {
        MDFe doc = new MdfeDocumentoBuilder(properties).construir(mdfe(), emitente);

        String chave = doc.getInfo().getChaveAcesso();
        assertThat(chave).hasSize(44).startsWith("3526").contains("11222333000181" + "58" + "001" + "000000007");
        String xml = doc.toString();
        assertThat(xml).contains("<qCTe>2</qCTe>").contains("<vCarga>300.00</vCarga>").contains("<qCarga>45.5000</qCarga>")
                .contains("<cMunDescarga>3550308</cMunDescarga>").contains("<cMunDescarga>3509502</cMunDescarga>")
                .contains("<chCTe>" + CHAVE_CTE + "</chCTe>").contains("<RNTRC>12345678</RNTRC>")
                .contains("<placa>ABC1D23</placa>").contains("<tpAmb>2</tpAmb>");
    }

    @Test
    void documentoAssinadoPassaNoXsdDoMdfe() throws Exception {
        MDFe doc = new MdfeDocumentoBuilder(properties).construir(mdfe(), emitente);

        String assinado = new com.fincatto.documentofiscal.utils.DFAssinaturaDigital(config).assinarDocumento(doc.toString(), "infMDFe");

        assertThat(com.fincatto.documentofiscal.validadores.DFXMLValidador.validaMDFe(assinado)).isTrue();
    }

    @Test
    void qrCodeSeguroCiotEContratantePassamNoXsdSemTipoDeTransportador() throws Exception {
        MDFe doc = new MdfeDocumentoBuilder(properties).construir(mdfe(), emitente);
        SefazEmissorMdfe.qrCode(doc, config);

        assertThat(doc.getMdfInfoSuplementar().getQrCodMDFe()).isEqualTo(
                "https://dfe-portal.svrs.rs.gov.br/mdfe/qrCode?chMDFe=" + doc.getInfo().getChaveAcesso() + "&tpAmb=2");
        String assinado = new com.fincatto.documentofiscal.utils.DFAssinaturaDigital(config).assinarDocumento(doc.toString(), "infMDFe");
        assertThat(assinado).contains("<infMDFeSupl>").contains("<nApol>APOL-1</nApol>").contains("<nAver>AVERB-1</nAver>")
                .contains("<CIOT>123456789012</CIOT>").contains("<infContratante>").contains("<tpCarga>05</tpCarga>")
                .doesNotContain("<tpTransp>").doesNotContain("<infPag>").doesNotContain("<infLotacao>");
        assertThat(com.fincatto.documentofiscal.validadores.DFXMLValidador.validaMDFe(assinado)).isTrue();
    }

    @Test
    void cargaLotacaoLevaCepsNcmEPagamentoDoFrete() throws Exception {
        MdfeCabecalho mdfe = mdfe();
        mdfe.getDocumentos().remove(1);
        mdfe.setProdutoNcm("87089990");
        mdfe.setCepCarregamento("01000000");
        mdfe.setCepDescarga("13000000");
        mdfe.setValorFrete(new BigDecimal("100.00"));
        for (String conta : new String[] {"PIX", "BANCO"}) {
            mdfe.setPagamentoPix("PIX".equals(conta) ? "fiscal@exemplo.com.br" : null);
            mdfe.setPagamentoBanco("001");
            mdfe.setPagamentoAgencia("1234");
            MDFe doc = new MdfeDocumentoBuilder(properties).construir(mdfe, emitente);
            SefazEmissorMdfe.qrCode(doc, config);
            String assinado = new com.fincatto.documentofiscal.utils.DFAssinaturaDigital(config).assinarDocumento(doc.toString(), "infMDFe");

            assertThat(assinado).contains("<infLotacao>").contains("<NCM>87089990</NCM>").contains("<vContrato>100.00</vContrato>")
                    .contains("<indPag>0</indPag>").contains("PIX".equals(conta) ? "<PIX>" : "<codBanco>001</codBanco>");
            assertThat(com.fincatto.documentofiscal.validadores.DFXMLValidador.validaMDFe(assinado)).isTrue();
        }
    }

    @Test
    void cargaPropriaLevaNFeSemSeguroCiotContratanteNemPagamentoEPassaNoXsd() throws Exception {
        for (int notas : new int[] {1, 2}) {
            MdfeCabecalho mdfe = cargaPropria(notas);
            MDFe doc = new MdfeDocumentoBuilder(properties).construir(mdfe, emitente);
            SefazEmissorMdfe.qrCode(doc, config);
            String assinado = new com.fincatto.documentofiscal.utils.DFAssinaturaDigital(config).assinarDocumento(doc.toString(), "infMDFe");

            assertThat(assinado).contains("<tpEmit>2</tpEmit>").contains("<infNFe><chNFe>" + CHAVE_NFE + "</chNFe>")
                    .contains("<qNFe>" + notas + "</qNFe>").contains("<prodPred>").contains("<qrCodMDFe>").contains("<tpAmb>2</tpAmb>")
                    .doesNotContain("<infCTe").doesNotContain("<qCTe>").doesNotContain("<seg>").doesNotContain("<CIOT>")
                    .doesNotContain("<infContratante>").doesNotContain("<infPag>").doesNotContain("<infANTT>")
                    .doesNotContain("<tpTransp>");
            assertThat(assinado.contains("<infLotacao>")).isEqualTo(notas == 1);
            assertThat(com.fincatto.documentofiscal.validadores.DFXMLValidador.validaMDFe(assinado)).isTrue();
        }
    }

    @Test
    void cargaPropriaComRntrcLevaSoOInfAntt() throws Exception {
        MdfeCabecalho mdfe = cargaPropria(2);
        mdfe.setRntrc("12345678");
        MDFe doc = new MdfeDocumentoBuilder(properties).construir(mdfe, emitente);
        String assinado = new com.fincatto.documentofiscal.utils.DFAssinaturaDigital(config).assinarDocumento(doc.toString(), "infMDFe");

        assertThat(assinado).contains("<infANTT><RNTRC>12345678</RNTRC></infANTT>");
        assertThat(com.fincatto.documentofiscal.validadores.DFXMLValidador.validaMDFe(assinado)).isTrue();
    }

    private MdfeCabecalho cargaPropria(int notas) {
        MdfeCabecalho mdfe = mdfe();
        mdfe.setTipoEmitente(MdfeCabecalho.CARGA_PROPRIA);
        mdfe.setRntrc(null);
        mdfe.setSeguradoraNome(null);
        mdfe.setSeguradoraCnpj(null);
        mdfe.setSeguroApolice(null);
        mdfe.setSeguroAverbacao(null);
        mdfe.setCiot(null);
        mdfe.setContratanteDocumentos(null);
        mdfe.setProdutoNcm("87089990");
        mdfe.setCepCarregamento("01000000");
        mdfe.setCepDescarga("13000000");
        mdfe.getDocumentos().clear();
        for (int i = 0; i < notas; i++) {
            mdfe.getDocumentos().add(MdfeDocumentoVinculado.builder()
                    .mdfeCabecalho(mdfe)
                    .notaFiscal(NotaFiscalEletronica.builder().chaveAcesso(CHAVE_NFE).build())
                    .municipioDescargaCodigoIbge(3509502).municipioDescargaNome("Campinas")
                    .build());
        }
        return mdfe;
    }

    @Test
    void manifestoSemSeguroEhRecusadoAntesDeEnviar() {
        MdfeCabecalho mdfe = mdfe();
        mdfe.setSeguroApolice(null);

        assertThatThrownBy(() -> emissor.autorizar(mdfe, emitente, configuracao))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS));
    }

    @Test
    void chaveEDeterministicaParaARetransmissao() {
        MdfeDocumentoBuilder builder = new MdfeDocumentoBuilder(properties);
        assertThat(builder.construir(mdfe(), emitente).getInfo().getChaveAcesso())
                .isEqualTo(builder.construir(mdfe(), emitente).getInfo().getChaveAcesso());
    }

    @Test
    void autorizadoPorCStat100ComProtocolo() throws Exception {
        when(facade.envioRecepcaoSinc(any())).thenAnswer(i -> envio("100", "Autorizado o uso do MDF-e", "135260000000001"));

        RetornoMdfe retorno = emissor.autorizar(mdfe(), emitente, configuracao);

        assertThat(retorno.resultado()).isEqualTo(RetornoMdfe.Resultado.AUTORIZADO);
        assertThat(retorno.protocolo()).isEqualTo("135260000000001");
        assertThat(retorno.chaveAcesso()).hasSize(44);
    }

    @Test
    void outroCStatEhRejeicaoSemProtocolo() throws Exception {
        when(facade.envioRecepcaoSinc(any())).thenAnswer(i -> envio("539", "Rejeicao: Duplicidade de MDF-e", null));

        RetornoMdfe retorno = emissor.autorizar(mdfe(), emitente, configuracao);

        assertThat(retorno.resultado()).isEqualTo(RetornoMdfe.Resultado.REJEITADO);
        assertThat(retorno.codigoStatus()).isEqualTo("539");
        assertThat(retorno.protocolo()).isNull();
    }

    @Test
    void duplicidade204ReconciliaPelaConsultaDaChave() throws Exception {
        when(facade.envioRecepcaoSinc(any())).thenAnswer(i -> envio("204", "Duplicidade de MDF-e", "1"));
        MDFeNotaConsultaRetorno consulta = mock(MDFeNotaConsultaRetorno.class);
        MDFProtocolo protocolo = mock(MDFProtocolo.class);
        MDFProtocoloInfo info = mock(MDFProtocoloInfo.class);
        when(info.getStatus()).thenReturn("100");
        when(info.getMotivo()).thenReturn("Autorizado");
        when(info.getNumeroProtocolo()).thenReturn("135260000000009");
        when(protocolo.getProtocoloInfo()).thenReturn(info);
        when(consulta.getProtocolo()).thenReturn(protocolo);
        when(facade.consultaMdfe(any())).thenReturn(consulta);

        RetornoMdfe retorno = emissor.autorizar(mdfe(), emitente, configuracao);

        assertThat(retorno.resultado()).isEqualTo(RetornoMdfe.Resultado.AUTORIZADO);
        assertThat(retorno.protocolo()).isEqualTo("135260000000009");
    }

    @Test
    void semRespostaDaSefazViraFalhaDeComunicacao() throws Exception {
        when(facade.envioRecepcaoSinc(any())).thenThrow(new java.net.SocketTimeoutException("timeout"));

        assertThatThrownBy(() -> emissor.autorizar(mdfe(), emitente, configuracao))
                .isInstanceOf(FalhaComunicacaoSefazException.class);
    }

    @Test
    void erroDeXsdDaBibliotecaViraDocumentoInvalidoNadaEnviado() throws Exception {
        when(facade.envioRecepcaoSinc(any())).thenThrow(new org.xml.sax.SAXException("cvc-complex-type"));

        assertThatThrownBy(() -> emissor.autorizar(mdfe(), emitente, configuracao))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO));
    }

    @Test
    void falhaAoPrepararCertificadoViraCertificadoInvalido() throws Exception {
        doReturn(null).when(emissor).criarFacade(any());
        org.mockito.Mockito.doThrow(new java.security.KeyStoreException("sem chave")).when(emissor).criarFacade(any());

        assertThatThrownBy(() -> emissor.autorizar(mdfe(), emitente, configuracao))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_INVALIDO));
    }

    @Test
    void trava_daConfigFactoryRecusaAntesDeQualquerFacade() throws Exception {
        when(configFactory.criarMdfe(any(), any(), any()))
                .thenThrow(new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));

        assertThatThrownBy(() -> emissor.autorizar(mdfe(), emitente, configuracao))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        verify(emissor, org.mockito.Mockito.never()).criarFacade(any());
    }

    @Test
    void encerramentoRegistradoComCStat135() throws Exception {
        MDFeRetorno registrado = evento(135, "Evento registrado", "891260000000001");
        when(facade.encerramento(any(), any(), any(), any(), any())).thenReturn(registrado);
        MdfeCabecalho mdfe = mdfe();
        mdfe.setChaveAcesso(CHAVE_CTE);
        mdfe.setProtocoloAutorizacao("135260000000001");
        mdfe.setDataEncerramento(LocalDate.of(2026, 10, 25));
        mdfe.setMunicipioEncerramentoCodigoIbge(3509502);

        RetornoEventoSefaz retorno = emissor.encerrar(mdfe, emitente, configuracao);

        assertThat(retorno.homologado()).isTrue();
        assertThat(retorno.protocolo()).isEqualTo("891260000000001");
        verify(facade).encerramento(CHAVE_CTE, "135260000000001", "3509502", LocalDate.of(2026, 10, 25), DFUnidadeFederativa.SP);
    }

    @Test
    void cancelamentoRejeitadoNaoEhHomologado() throws Exception {
        MDFeRetorno rejeitado = evento(218, "Rejeicao: MDF-e ja cancelado", null);
        when(facade.cancelaMdfe(any(), any(), any())).thenReturn(rejeitado);
        MdfeCabecalho mdfe = mdfe();
        mdfe.setChaveAcesso(CHAVE_CTE);
        mdfe.setProtocoloAutorizacao("135260000000001");
        mdfe.setJustificativaCancelamento("Viagem desfeita por problema no veiculo");

        RetornoEventoSefaz retorno = emissor.cancelar(mdfe, emitente, configuracao);

        assertThat(retorno.homologado()).isFalse();
        assertThat(retorno.codigoStatus()).isEqualTo("218");
        verify(facade).cancelaMdfe(CHAVE_CTE, "135260000000001", "Viagem desfeita por problema no veiculo");
    }

    private static MDFEnvioRetornoDados envio(String status, String motivo, String numeroProtocolo) {
        MDFEnvioRetorno retorno = mock(MDFEnvioRetorno.class);
        when(retorno.getStatus()).thenReturn(status);
        when(retorno.getMotivo()).thenReturn(motivo);
        if (numeroProtocolo != null) {
            MDFProtocoloInfo info = mock(MDFProtocoloInfo.class);
            when(info.getStatus()).thenReturn(status);
            when(info.getMotivo()).thenReturn(motivo);
            when(info.getNumeroProtocolo()).thenReturn(numeroProtocolo);
            MDFProtocolo protocolo = mock(MDFProtocolo.class);
            when(protocolo.getProtocoloInfo()).thenReturn(info);
            when(retorno.getMdfProtocolo()).thenReturn(protocolo);
        }
        MDFEnvioRetornoDados dados = mock(MDFEnvioRetornoDados.class);
        when(dados.getRetorno()).thenReturn(retorno);
        return dados;
    }

    private static MDFeRetorno evento(int status, String motivo, String protocolo) {
        MDFeInfoEventoRetorno info = mock(MDFeInfoEventoRetorno.class);
        when(info.getCodigoStatus()).thenReturn(status);
        when(info.getMotivo()).thenReturn(motivo);
        when(info.getNumeroProtocolo()).thenReturn(protocolo);
        when(info.getDataHoraRegistro()).thenReturn(ZonedDateTime.now());
        MDFeRetorno retorno = mock(MDFeRetorno.class);
        when(retorno.getEventoRetorno()).thenReturn(info);
        return retorno;
    }

    private MdfeCabecalho mdfe() {
        MdfeCabecalho mdfe = MdfeCabecalho.builder()
                .empresaId(1L).serie("1").numero(7L).ambiente(AmbienteFiscal.HOMOLOGACAO).uf("SP").rntrc("12345678")
                .veiculoPlaca("ABC1D23").veiculoUf("SP").veiculoRenavam("12345678901")
                .veiculoTaraKg(new BigDecimal("3500")).veiculoCapacidadeKg(new BigDecimal("10000"))
                .condutorNome("JOAO DA SILVA").condutorCpf("52998224725")
                .municipioCarregamentoCodigoIbge(3550308).municipioCarregamentoNome("Sao Paulo")
                .dataInicioViagem(LocalDate.of(2026, 10, 24))
                .valorTotalCarga(new BigDecimal("300.00")).pesoBrutoTotal(new BigDecimal("45.5"))
                .dataEmissao(Instant.parse("2026-10-24T15:00:00Z"))
                .seguroResponsavel("EMITENTE").seguradoraNome("SEGURADORA DE TESTE").seguradoraCnpj("33000167000101")
                .seguroApolice("APOL-1").seguroAverbacao("AVERB-1").tipoCarga("05").produtoPredominante("Autopecas")
                .ciot("123456789012").ciotDocumento("11222333000181").contratanteDocumentos("99888777000166")
                .build();
        mdfe.setId(42L);
        mdfe.getDocumentos().add(documento(mdfe, 3550308, "Sao Paulo"));
        mdfe.getDocumentos().add(documento(mdfe, 3509502, "Campinas"));
        return mdfe;
    }

    private MdfeDocumentoVinculado documento(MdfeCabecalho mdfe, int ibge, String municipio) {
        return MdfeDocumentoVinculado.builder()
                .mdfeCabecalho(mdfe)
                .cteCabecalho(CteCabecalho.builder().chaveAcesso(CHAVE_CTE).build())
                .municipioDescargaCodigoIbge(ibge).municipioDescargaNome(municipio)
                .build();
    }
}
