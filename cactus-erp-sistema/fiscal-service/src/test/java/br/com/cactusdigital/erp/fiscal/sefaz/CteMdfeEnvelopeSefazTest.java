package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFConfig;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.utils.DFHttpClient;
import com.fincatto.documentofiscal.validadores.DFXMLValidador;
import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Eventos de CT-e (cancelamento) e MDF-e (encerramento e cancelamento) pelo código real da biblioteca: monta, assina com
 * certificado autoassinado gerado aqui, e entrega o envelope SOAP a um {@link DFHttpClient} falso que o captura. Nada
 * sai pela rede. O XML assinado é validado contra o XSD oficial (no MDF-e a biblioteca não valida eventos sozinha).
 */
class CteMdfeEnvelopeSefazTest {

    private static final String CHAVE_CTE = "35261011222333000181570010000000091000000099";
    private static final String CHAVE_MDFE = "35261011222333000181580010000000071000000070";
    private static final String PACOTE_MDFE = "schemas/PL_MDFe_300b_NT012025_1.03/";

    private static CactusCTeConfig configCte;
    private static CactusMDFeConfig configMdfe;

    @BeforeAll
    static void certificadoDeTeste() throws Exception {
        KeyStore keyStore = CertificadoDeTeste.gerar("teste", "EMPRESA TESTE:11222333000181");
        var certificado = new CertificadoDigitalProvider.CertificadoA1(keyStore, CertificadoDeTeste.SENHA, "teste",
                (X509Certificate) keyStore.getCertificate("teste"));
        var cadeia = new CadeiaCertificadosProvider.CadeiaCertificados(null, "");
        configCte = new CactusCTeConfig(DFUnidadeFederativa.SP, DFAmbiente.HOMOLOGACAO, certificado, cadeia);
        configMdfe = new CactusMDFeConfig(DFUnidadeFederativa.SP, DFAmbiente.HOMOLOGACAO, certificado, cadeia);
    }

    @Test
    void cancelamentoDeCteVaiParaHomologacaoAssinadoEValidoNoXsd() throws Exception {
        Envio envio = capturar("com.fincatto.documentofiscal.cte400.webservices.WSCancelamento", configCte, "cancelaNota",
                new Class<?>[] {String.class, String.class, String.class},
                CHAVE_CTE, "135260000000001", "Cancelamento de teste em homologacao");

        assertThat(envio.url()).contains("homologacao");
        String evento = extrair(envio.envelope(), "eventoCTe");
        assertThat(evento).contains("<tpAmb>2</tpAmb>").contains("<tpEvento>110111</tpEvento>").contains("<Signature");
        assertThat(DFXMLValidador.validaEventoCTe400(evento)).isTrue();
    }

    @Test
    void encerramentoDeMdfeVaiParaHomologacaoAssinadoEValidoNoXsd() throws Exception {
        Envio envio = capturar("com.fincatto.documentofiscal.mdfe3.webservices.WSEncerramento", configMdfe, "encerraMdfe",
                new Class<?>[] {String.class, String.class, String.class, LocalDate.class, DFUnidadeFederativa.class},
                CHAVE_MDFE, "935260000000001", "3509502", LocalDate.of(2026, 10, 25), DFUnidadeFederativa.SP);

        assertThat(envio.url()).contains("homologacao");
        String evento = extrair(envio.envelope(), "eventoMDFe");
        assertThat(evento).contains("<tpAmb>2</tpAmb>").contains("<tpEvento>110112</tpEvento>").contains("<Signature");
        assertThat(DFXMLValidador.validaEventoMDFe(evento)).isTrue();
        validarDetalhe(evento, "evEncMDFe", "evEncMDFe_v3.00.xsd");
    }

    @Test
    void cancelamentoDeMdfeVaiParaHomologacaoAssinadoEValidoNoXsd() throws Exception {
        Envio envio = capturar("com.fincatto.documentofiscal.mdfe3.webservices.WSCancelamento", configMdfe, "cancelaNota",
                new Class<?>[] {String.class, String.class, String.class},
                CHAVE_MDFE, "935260000000001", "Viagem desfeita por problema no veiculo");

        assertThat(envio.url()).contains("homologacao");
        String evento = extrair(envio.envelope(), "eventoMDFe");
        assertThat(evento).contains("<tpAmb>2</tpAmb>").contains("<tpEvento>110111</tpEvento>").contains("<Signature");
        assertThat(DFXMLValidador.validaEventoMDFe(evento)).isTrue();
        validarDetalhe(evento, "evCancMDFe", "evCancMDFe_v3.00.xsd");
    }

    private record Envio(String url, String envelope) {
    }

    private static final class EnvioInterceptado extends IOException {
        private final transient Envio envio;

        private EnvioInterceptado(Envio envio) {
            this.envio = envio;
        }
    }

    /** Executa o web service da biblioteca (classe de pacote) com um cliente HTTP que só captura o que seria enviado. */
    private static Envio capturar(String classe, DFConfig config, String metodo, Class<?>[] tipos, Object... argumentos)
            throws Exception {
        DFHttpClient http = mock(DFHttpClient.class);
        when(http.postSoap(anyString(), anyString(), anyString())).thenAnswer(i -> {
            throw new EnvioInterceptado(new Envio(i.getArgument(0), i.getArgument(2)));
        });
        Class<?> tipo = Class.forName(classe);
        Constructor<?> construtor = tipo.getDeclaredConstructors()[0];
        construtor.setAccessible(true);
        Object servico = construtor.newInstance(config, http);
        Method alvo = tipo.getDeclaredMethod(metodo, tipos);
        alvo.setAccessible(true);

        Envio[] capturado = new Envio[1];
        assertThatThrownBy(() -> alvo.invoke(servico, argumentos))
                .isInstanceOfSatisfying(InvocationTargetException.class, e -> {
                    assertThat(e.getCause()).isInstanceOf(EnvioInterceptado.class);
                    capturado[0] = ((EnvioInterceptado) e.getCause()).envio;
                });
        return capturado[0];
    }

    private static String extrair(String envelope, String raiz) {
        Matcher m = Pattern.compile("<" + raiz + "[ >].*</" + raiz + ">", Pattern.DOTALL).matcher(envelope);
        assertThat(m.find()).as(envelope).isTrue();
        return m.group();
    }

    /** O XSD do evento trata {@code detEvento} como livre; o conteúdo tem schema próprio. */
    private static void validarDetalhe(String evento, String elemento, String xsd) throws Exception {
        String detalhe = extrair(evento, elemento);
        if (!detalhe.substring(0, detalhe.indexOf('>')).contains("xmlns")) {
            detalhe = detalhe.replaceFirst("<" + elemento, "<" + elemento + " xmlns=\"http://www.portalfiscal.inf.br/mdfe\"");
        }
        var url = DFXMLValidador.class.getClassLoader().getResource(PACOTE_MDFE + xsd);
        assertThat(url).as(xsd).isNotNull();
        SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(url).newValidator()
                .validate(new StreamSource(new StringReader(detalhe)));
    }
}
