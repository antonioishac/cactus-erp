package br.com.cactusdigital.erp.fiscal.sefaz;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.ProviderException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import javax.security.auth.login.FailedLoginException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;

/**
 * A3-01/A3-02: provedores de certificado (A1 por arquivo e A3 simulado por KeyStore PKCS12 em memória) e trava
 * "somente homologação". Nada aqui toca certificado real, token, PIN ou SEFAZ.
 */
class CertificadoA3Test {

    private static KeyStore valido;
    private static KeyStore vencido;

    @BeforeAll
    static void gerar() throws Exception {
        valido = CertificadoDeTeste.gerar("a3", "EMPRESA FICTICIA A3");
        vencido = CertificadoDeTeste.gerar("velho", "EMPRESA FICTICIA VENCIDA", "-5d", 1);
    }

    // ---------- helpers ----------

    private static FiscalProperties.Certificado a1(String arquivo) {
        return new FiscalProperties.Certificado(arquivo, CertificadoDeTeste.SENHA, null, null, null, null, null, null, null);
    }

    private static FiscalProperties.Certificado a3(Boolean somenteHml, String justificativa, String thumbprint, String cn) {
        return new FiscalProperties.Certificado(null, null, "WINDOWS_MY", somenteHml, justificativa, thumbprint, cn, null, null);
    }

    private static FiscalProperties props(Map<String, FiscalProperties.Certificado> certificados) {
        return new FiscalProperties(false, certificados, null, null);
    }

    private static EmpresaConfiguracaoFiscalDTO config(String tipo, String alias) {
        return new EmpresaConfiguracaoFiscalDTO(1L, tipo, alias, "HOMOLOGACAO", "1", 1L, "1", 1L, "1", 1L, "1", 1L, "1", 1L);
    }

    /** "Token" falso: devolve o KeyStore em memória e conta as tentativas de abertura. */
    private static class TokenFalso extends ProvedorCertificadoA3 {
        final AtomicInteger aberturas = new AtomicInteger();
        private final KeyStore resposta;
        private final Exception falha;

        TokenFalso(KeyStore resposta, Exception falha) {
            this.resposta = resposta;
            this.falha = falha;
        }

        @Override
        public TipoCertificado tipo() {
            return TipoCertificado.WINDOWS_MY;
        }

        @Override
        protected KeyStore abrirKeyStore(String alias, FiscalProperties.Certificado configuracao) throws Exception {
            aberturas.incrementAndGet();
            if (falha != null) {
                throw falha;
            }
            return resposta;
        }
    }

    private static CertificadoDigitalProvider dispatcher(FiscalProperties p, ProvedorCertificado... provedores) {
        return new CertificadoDigitalProvider(p, List.of(provedores));
    }

    // ---------- A3-01: provedores ----------

    @Test
    void a1PorArquivoContinuaFuncionando(@TempDir Path pasta) throws Exception {
        Path arquivo = CertificadoDeTeste.salvar(valido, pasta);
        var provider = dispatcher(props(Map.of("a1", a1(arquivo.toUri().toString()))),
                new ProvedorCertificadoA1Arquivo(new DefaultResourceLoader()));

        var certificado = provider.obter(config("A1", "a1"));

        assertThat(certificado.aliasChave()).isEqualTo("a3");
        assertThat(certificado.senha()).isEqualTo(CertificadoDeTeste.SENHA);
        assertThat(certificado.certificado().getSubjectX500Principal().getName()).contains("EMPRESA FICTICIA A3");
    }

    @Test
    void a3PorAliasUsaOKeyStoreDoDispositivoSemSenha() {
        var token = new TokenFalso(valido, null);
        var provider = dispatcher(props(Map.of("a3", a3(null, null, null, null))), token);

        var certificado = provider.obter(config("A3", "a3"));

        assertThat(certificado.aliasChave()).isEqualTo("a3");
        assertThat(certificado.senha()).isEmpty();
        assertThat(token.aberturas).hasValue(1);
    }

    @Test
    void aliasA3Inexistente() {
        var provider = dispatcher(props(Map.of()), new TokenFalso(valido, null));

        assertThatThrownBy(() -> provider.obter(config("A3", "nao-existe")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO));
    }

    @Test
    void tipoDaEmpresaDivergenteDoAliasEhRecusado() {
        var provider = dispatcher(props(Map.of("a3", a3(null, null, null, null))), new TokenFalso(valido, null));

        assertThatThrownBy(() -> provider.obter(config("A1", "a3")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_INVALIDO));
    }

    @Test
    void selecaoPorThumbprintEPorCn() throws Exception {
        String thumb = CertificadoDeTeste.thumbprint(valido, "a3");
        var provedor = new TokenFalso(valido, null);

        assertThat(provedor.obter("x", a3(null, null, thumb.toUpperCase(), null)).aliasChave()).isEqualTo("a3");
        assertThat(provedor.obter("x", a3(null, null, null, "ficticia a3")).aliasChave()).isEqualTo("a3");
        assertThatThrownBy(() -> provedor.obter("x", a3(null, null, "00".repeat(20), null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_INVALIDO));
    }

    @Test
    void certificadoA3VencidoFalhaClaro() {
        var provider = dispatcher(props(Map.of("a3", a3(null, null, null, null))), new TokenFalso(vencido, null));

        assertThatThrownBy(() -> provider.obter(config("A3", "a3")))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_INVALIDO);
                    assertThat(e.getMessage()).contains("vencido");
                });
    }

    @Test
    void pinErradoFalhaUmaVezEBloqueiaNovasTentativas() {
        var token = new TokenFalso(null, new IOException("keystore load failed", new FailedLoginException("CKR_PIN_INCORRECT")));
        var provider = dispatcher(props(Map.of("a3", a3(null, null, null, null))), token);

        assertThatThrownBy(() -> provider.obter(config("A3", "a3")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_PIN_INVALIDO));
        assertThat(token.aberturas).hasValue(1);

        // Segunda operação: nem encosta no token (insistir bloquearia o dispositivo).
        assertThatThrownBy(() -> provider.obter(config("A3", "a3")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_PIN_INVALIDO));
        assertThat(token.aberturas).hasValue(1);
    }

    @Test
    void tokenAusenteFalhaSemRetryAutomatico() {
        var token = new TokenFalso(null, new ProviderException("No token present"));
        var provider = dispatcher(props(Map.of("a3", a3(null, null, null, null))), token);

        assertThatThrownBy(() -> provider.obter(config("A3", "a3")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_TOKEN_INDISPONIVEL));
        assertThat(token.aberturas).as("uma tentativa por operação, sem retry").hasValue(1);
    }

    @Test
    void mensagemDeErroNaoVazaDetalhesDoDriver() {
        var token = new TokenFalso(null, new IOException("PIN 123456 rejeitado pelo slot 3", new FailedLoginException("CKR_PIN_INCORRECT")));

        assertThatThrownBy(() -> token.obter("a3", a3(null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .message().doesNotContain("123456");
    }

    @Test
    void pkcs11SemConsoleFalhaClaroSemTentarAbrirOToken() {
        var provedor = new ProvedorCertificadoPkcs11(alias -> null);
        var cfg = new FiscalProperties.Certificado(null, null, "PKCS11", null, null, null, null, "C:/driver/inexistente.dll", null);

        assertThatThrownBy(() -> provedor.obter("a3", cfg))
                .isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode())
                        .isIn(FiscalErrorCode.CERTIFICADO_PIN_INDISPONIVEL, FiscalErrorCode.CERTIFICADO_A3_NAO_SUPORTADO));
    }

    @Test
    void pkcs11SemBibliotecaConfigurada() {
        var provedor = new ProvedorCertificadoPkcs11(alias -> "x".toCharArray());
        var cfg = new FiscalProperties.Certificado(null, null, "PKCS11", null, null, null, null, null, null);

        assertThatThrownBy(() -> provedor.obter("a3", cfg))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_NAO_CONFIGURADO));
    }

    // ---------- A3-02: trava somente homologação ----------

    private static TravaSomenteHomologacao trava(Map<String, FiscalProperties.Certificado> certificados) {
        return new TravaSomenteHomologacao(props(certificados));
    }

    private static void assertTravada(Runnable acao) {
        assertThatThrownBy(acao::run).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getErrorCode()).isEqualTo(FiscalErrorCode.CERTIFICADO_SOMENTE_HOMOLOGACAO);
            assertThat(e.getErrorCode().codigo()).isEqualTo("FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO");
            assertThat(e.getErrorCode().httpStatusPadrao().value()).isEqualTo(422);
        });
    }

    @Test
    void travaEhPadraoParaA3ENaoParaA1() {
        var trava = trava(Map.of("a3", a3(null, null, null, null), "a1", a1("file:/x.pfx")));

        assertTravada(() -> trava.verificar(config("A3", "a3"), AmbienteFiscal.PRODUCAO));
        trava.verificar(config("A1", "a1"), AmbienteFiscal.PRODUCAO); // A1 não é afetado
        trava.verificar(config("A3", "a3"), AmbienteFiscal.HOMOLOGACAO); // homologação passa
    }

    @Test
    void a3SemAliasResolvivelEhFailClosedEmProducao() {
        var trava = trava(Map.of());

        assertTravada(() -> trava.verificar(config("A3", "fantasma"), AmbienteFiscal.PRODUCAO));
        assertTravada(() -> trava.verificar(config("A3", null), AmbienteFiscal.PRODUCAO));
    }

    @Test
    void desligarATravaExigeJustificativaAuditada() {
        var semJustificativa = trava(Map.of("a3", a3(false, " ", null, null)));
        assertTravada(() -> semJustificativa.verificar(config("A3", "a3"), AmbienteFiscal.PRODUCAO));

        var comJustificativa = trava(Map.of("a3", a3(false, "Autorização expressa do titular em 2027-01-10", null, null)));
        comJustificativa.verificar(config("A3", "a3"), AmbienteFiscal.PRODUCAO);
    }

    @Test
    void travaBarraProducaoEmTodasAsOperacoesAntesDeAbrirOToken() {
        var certificadoProvider = mock(CertificadoDigitalProvider.class);
        var cadeiaProvider = mock(CadeiaCertificadosProvider.class);
        var properties = props(Map.of("a3", a3(null, null, null, null)));
        var factory = new NfeConfigFactory(properties, certificadoProvider, cadeiaProvider, new TravaSomenteHomologacao(properties));
        var eventos = new SefazEventosNfe(factory);
        var emissor = new SefazEmissorNfe(factory, mock(NfeDocumentoBuilder.class));

        var nota = new NotaFiscalEletronica();
        nota.setAmbiente(AmbienteFiscal.PRODUCAO);
        nota.setChaveAcesso("3".repeat(44));
        var emitente = mock(EmpresaFiscalDTO.class);
        var cfg = config("A3", "a3");

        assertTravada(() -> emissor.autorizar(nota, emitente, null, null, cfg, null));
        assertTravada(() -> eventos.cancelar(nota, emitente, cfg, "justificativa com mais de quinze caracteres"));
        assertTravada(() -> eventos.corrigir(nota, emitente, cfg, "texto de correcao com mais de quinze caracteres", 1));
        assertTravada(() -> eventos.consultarCancelamento(nota, emitente, cfg));
        assertTravada(() -> eventos.inutilizar(AmbienteFiscal.PRODUCAO, emitente, cfg, "1", 1, 2, 26, "justificativa com mais de quinze caracteres"));

        // O token (e o PIN) nem foi tocado: a recusa vem antes de resolver o certificado.
        verifyNoInteractions(certificadoProvider);
        verify(cadeiaProvider, never()).obter(any());
    }

    @Test
    void homologacaoPassaPelaTravaEChegaAoCertificado() throws Exception {
        var properties = props(Map.of("a3", a3(null, null, null, null)));
        var certificadoProvider = new CertificadoDigitalProvider(properties, List.of(new TokenFalso(valido, null)));
        var cadeiaProvider = mock(CadeiaCertificadosProvider.class);
        when(cadeiaProvider.obter(AmbienteFiscal.HOMOLOGACAO)).thenReturn(new CadeiaCertificadosProvider.CadeiaCertificados(null, ""));
        var factory = new NfeConfigFactory(properties, certificadoProvider, cadeiaProvider, new TravaSomenteHomologacao(properties));
        var emitente = new EmpresaFiscalDTO(1L, "EMPRESA FICTICIA", null, "11222333000181", null, "3", null, null, null, null, null, null, null, "SP", null, 35);

        var nfeConfig = factory.criar(AmbienteFiscal.HOMOLOGACAO, emitente, config("A3", "a3"));

        assertThat(nfeConfig.getCertificadoAlias()).isEqualTo("a3");
        assertThat(nfeConfig.getCertificadoSenha()).isEmpty();
    }
}
