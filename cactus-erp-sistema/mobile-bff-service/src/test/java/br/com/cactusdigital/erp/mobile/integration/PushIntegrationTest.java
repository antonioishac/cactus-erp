package br.com.cactusdigital.erp.mobile.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.mobile.push.WebPushCriptografia;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Push de ponta a ponta: assinatura, aviso aos outros aparelhos da empresa (num "serviço de push" local) e limpeza de expirados. */
@Testcontainers
@SpringBootTest
class PushIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    static final KeyPair VAPID = novoPar();
    static final HttpServer SERVIDOR_PUSH = iniciarServidor();
    static final List<Recebido> RECEBIDOS = new CopyOnWriteArrayList<>();
    static volatile CountDownLatch espera = new CountDownLatch(1);
    static volatile int respostaPush = 201;

    record Recebido(String caminho, String autorizacao, String codificacao, int tamanho) {}

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.mobile.push.vapid-publica", () -> WebPushCriptografia.base64Url(WebPushCriptografia.pontoNaoComprimido((ECPublicKey) VAPID.getPublic())));
        registry.add("cactus.mobile.push.vapid-privada", () -> {
            byte[] bruto = ((java.security.interfaces.ECPrivateKey) VAPID.getPrivate()).getS().toByteArray();
            byte[] d = new byte[32];
            int n = Math.min(bruto.length, 32);
            System.arraycopy(bruto, bruto.length - n, d, 32 - n, n);
            return WebPushCriptografia.base64Url(d);
        });
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    static KeyPair novoPar() {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
            g.initialize(new ECGenParameterSpec("secp256r1"));
            return g.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static HttpServer iniciarServidor() {
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            s.createContext("/", troca -> {
                int tamanho = troca.getRequestBody().readAllBytes().length;
                RECEBIDOS.add(new Recebido(troca.getRequestURI().getPath(), troca.getRequestHeaders().getFirst("Authorization"),
                        troca.getRequestHeaders().getFirst("Content-Encoding"), tamanho));
                troca.sendResponseHeaders(respostaPush, -1);
                troca.close();
                espera.countDown();
            });
            s.start();
            return s;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @AfterAll
    static void parar() {
        SERVIDOR_PUSH.stop(0);
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("DELETE FROM push_assinatura");
        jdbc.update("DELETE FROM alerta_leitura");
        jdbc.update("DELETE FROM alerta_historico");
        RECEBIDOS.clear();
        espera = new CountDownLatch(1);
        respostaPush = 201;
    }

    private static RequestPostProcessor usuario(long empresaId, long usuarioId) {
        return jwt().jwt(j -> j.claim("empresaId", empresaId).claim("usuarioId", usuarioId).claim("login", "u" + usuarioId));
    }

    private String endpoint(String nome) {
        return "http://127.0.0.1:" + SERVIDOR_PUSH.getAddress().getPort() + "/push/" + nome;
    }

    private void assinar(RequestPostProcessor quem, String nome) throws Exception {
        KeyPair navegador = novoPar();
        String p256dh = WebPushCriptografia.base64Url(WebPushCriptografia.pontoNaoComprimido((ECPublicKey) navegador.getPublic()));
        String auth = WebPushCriptografia.base64Url(new byte[16]);
        mvc.perform(post("/api/v1/push/assinaturas").with(quem).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"endpoint\":\"" + endpoint(nome) + "\",\"keys\":{\"p256dh\":\"" + p256dh + "\",\"auth\":\"" + auth + "\"}}"))
                .andExpect(status().isNoContent());
    }

    private void alertaGrave(RequestPostProcessor quem, String chave) throws Exception {
        mvc.perform(post("/api/v1/alertas/sincronizar").with(quem).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tiposAvaliados\":[\"ESTOQUE\"],\"itens\":[{\"tipo\":\"ESTOQUE\",\"chave\":\"" + chave
                                + "\",\"titulo\":\"Produto acabando\",\"grave\":true}]}"))
                .andExpect(status().isOk());
    }

    @Test
    void chavePublicaFicaDisponivelQuandoConfigurada() throws Exception {
        mvc.perform(get("/api/v1/push/chave-publica").with(usuario(1, 1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.habilitado").value(true)).andExpect(jsonPath("$.chavePublica").isNotEmpty());
    }

    @Test
    void alertaGraveNovoAvisaOsOutrosAparelhosDaEmpresaMasNaoQuemSincronizou() throws Exception {
        var ana = usuario(1, 10);
        var bia = usuario(1, 11);
        var outraEmpresa = usuario(2, 20);
        assinar(ana, "ana");
        assinar(bia, "bia");
        assinar(outraEmpresa, "outra");

        alertaGrave(ana, "a");

        assertThat(espera.await(10, TimeUnit.SECONDS)).as("push recebido").isTrue();
        TimeUnit.MILLISECONDS.sleep(500); // dá tempo de um envio indevido aparecer
        assertThat(RECEBIDOS).hasSize(1);
        Recebido r = RECEBIDOS.get(0);
        assertThat(r.caminho()).isEqualTo("/push/bia");
        assertThat(r.codificacao()).isEqualTo("aes128gcm");
        assertThat(r.tamanho()).isGreaterThan(16 + 4 + 1 + 65 + 16);
        assertAutorizacaoVapid(r.autorizacao());

        // o mesmo alerta de novo não é novo: não avisa outra vez
        RECEBIDOS.clear();
        alertaGrave(ana, "a");
        TimeUnit.MILLISECONDS.sleep(500);
        assertThat(RECEBIDOS).isEmpty();
    }

    @Test
    void assinaturaExpiradaEhRemovida() throws Exception {
        assinar(usuario(1, 11), "bia");
        respostaPush = 410;
        alertaGrave(usuario(1, 10), "a");
        assertThat(espera.await(10, TimeUnit.SECONDS)).isTrue();
        for (int i = 0; i < 20 && jdbc.queryForObject("SELECT COUNT(*) FROM push_assinatura", Integer.class) > 0; i++) {
            TimeUnit.MILLISECONDS.sleep(200);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM push_assinatura", Integer.class)).isZero();
    }

    @Test
    void cancelarSoApagaAAssinaturaDoProprioUsuario() throws Exception {
        assinar(usuario(1, 11), "bia");
        mvc.perform(delete("/api/v1/push/assinaturas").param("endpoint", endpoint("bia")).with(usuario(1, 99)))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM push_assinatura", Integer.class)).isEqualTo(1);
        mvc.perform(delete("/api/v1/push/assinaturas").param("endpoint", endpoint("bia")).with(usuario(1, 11)))
                .andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM push_assinatura", Integer.class)).isZero();
    }

    /** "vapid t=<jwt>, k=<chave pública>": a assinatura do JWT confere com a chave pública do servidor. */
    private static void assertAutorizacaoVapid(String cabecalho) throws Exception {
        assertThat(cabecalho).startsWith("vapid t=");
        String[] partes = cabecalho.substring("vapid t=".length()).split(", k=");
        assertThat(partes[1]).isEqualTo(WebPushCriptografia.base64Url(WebPushCriptografia.pontoNaoComprimido((ECPublicKey) VAPID.getPublic())));
        String[] jwt = partes[0].split("\\.");
        Signature s = Signature.getInstance("SHA256withECDSAinP1363Format");
        s.initVerify(VAPID.getPublic());
        s.update((jwt[0] + "." + jwt[1]).getBytes());
        assertThat(s.verify(Base64.getUrlDecoder().decode(jwt[2]))).isTrue();
        String corpo = new String(Base64.getUrlDecoder().decode(jwt[1]));
        assertThat(corpo).contains("\"aud\":\"http://127.0.0.1:").contains("\"sub\":\"mailto:");
    }
}
