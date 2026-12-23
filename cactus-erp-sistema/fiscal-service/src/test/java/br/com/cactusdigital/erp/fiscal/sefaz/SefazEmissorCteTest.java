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

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EnderecoClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.CteComponente;
import br.com.cactusdigital.erp.fiscal.entity.TipoTomadorCte;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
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
    private final CteDocumentoBuilder builder = new CteDocumentoBuilder();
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
                .contains("<vTPrest>100.00</vTPrest>").contains("<xNome>Pedagio</xNome>").contains("<RNTRC>12345678</RNTRC>")
                .contains("<toma>3</toma>").contains("<indIEToma>2</indIEToma>").contains("<cMunFim>3509502</cMunFim>")
                .contains("<tpMed>PESO BRUTO</tpMed>").contains("<proPred>Autopecas</proPred>");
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
    void autorizadoPorCStat100ComProtocolo() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenAnswer(i -> envio("100", "Autorizado o uso do CT-e", "135260000000001"));

        RetornoCte retorno = emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao);

        assertThat(retorno.resultado()).isEqualTo(RetornoCte.Resultado.AUTORIZADO);
        assertThat(retorno.protocolo()).isEqualTo("135260000000001");
        assertThat(retorno.chaveAcesso()).hasSize(44);
    }

    @Test
    void outroCStatEhRejeicao() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenAnswer(i -> envio("539", "Rejeicao: duplicidade com diferenca na chave", null));

        RetornoCte retorno = emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao);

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

        RetornoCte retorno = emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao);

        assertThat(retorno.resultado()).isEqualTo(RetornoCte.Resultado.AUTORIZADO);
        assertThat(retorno.protocolo()).isEqualTo("135260000000009");
    }

    @Test
    void semRespostaViraFalhaDeComunicacao() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenThrow(new java.net.SocketTimeoutException("timeout"));

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao))
                .isInstanceOf(FalhaComunicacaoSefazException.class);
    }

    @Test
    void erroDeXsdViraDocumentoInvalido() throws Exception {
        when(facade.enviaCTe(any(CTeNota.class))).thenThrow(new org.xml.sax.SAXException("cvc-complex-type"));

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO));
    }

    @Test
    void travaDaConfigFactoryRecusaAntesDeQualquerFacade() throws Exception {
        when(configFactory.criarCte(any(), any(), any())).thenThrow(new BusinessException(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO));
        verify(emissor, never()).criarFacade(any());
    }

    @Test
    void falhaAoPrepararCertificadoViraCertificadoInvalido() throws Exception {
        doThrow(new java.security.KeyStoreException("sem chave")).when(emissor).criarFacade(any());

        assertThatThrownBy(() -> emissor.autorizar(cte("00", "18.00"), emitente("3"), destinatario, transportadora, configuracao))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_INVALIDO));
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
        cte.getComponentes().add(CteComponente.builder().cteCabecalho(cte).nome("Pedagio").valor(new BigDecimal("10.00")).build());
        return cte;
    }
}
