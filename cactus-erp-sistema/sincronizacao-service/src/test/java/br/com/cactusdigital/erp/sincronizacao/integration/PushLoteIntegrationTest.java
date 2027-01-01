package br.com.cactusdigital.erp.sincronizacao.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Push de lotes do PDV com MySQL real: idempotência por (loja, dispositivo, tipo, idOrigem), rejeição e isolamento por loja. */
@Testcontainers
// Os consumidores ficam desligados: o push não depende do broker, e o teste roda sem RabbitMQ.
@SpringBootTest(properties = {"cactus.sincronizacao.outbox-relay-fixed-delay-ms=3600000",
        "spring.rabbitmq.listener.simple.auto-startup=false"})
class PushLoteIntegrationTest {

    private static final String URL = "/api/v1/sync/lotes";

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static String lote(long lojaId, String dispositivo, String idOrigem) {
        return """
                {"lojaId":%d,"dispositivoId":"%s","tipoRegistro":"ESTOQUE_MOVIMENTO",
                 "registros":[{"idOrigem":"%s","payload":{"produtoId":1,"depositoId":1,"tipoMovimento":"SAIDA","quantidade":2}}]}
                """.formatted(lojaId, dispositivo, idOrigem);
    }

    private int registros(String dispositivo, String idOrigem) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM registro_sincronizacao WHERE dispositivo_id = ? AND id_origem = ?",
                Integer.class, dispositivo, idOrigem);
    }

    @Test
    void reenvioDoMesmoIdOrigemNaoDuplica() throws Exception {
        String corpo = lote(1, "PDV-A", "100");
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultados[0].situacao").value("ACEITO"));
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultados[0].situacao").value("ACEITO"));
        assertThat(registros("PDV-A", "100")).isEqualTo(1);
    }

    @Test
    void idOrigemReaproveitadoComOutroConteudoEhRecusadoEOReenvioNao() throws Exception {
        String modelo = """
                {"lojaId":1,"dispositivoId":"PDV-F","tipoRegistro":"ESTOQUE_MOVIMENTO",
                 "registros":[{"idOrigem":"600","payload":{"produtoId":1,"depositoId":%s,"tipoMovimento":"SAIDA","quantidade":%s,
                 "origemCriadoEm":"%s"}}]}
                """;
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(modelo.formatted(1, "2", "2027-01-01T10:00:00")))
                .andExpect(jsonPath("$.resultados[0].situacao").value("ACEITO"));
        // mesmo registro, com configuração mudada e número escrito de outro jeito: reenvio normal
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(modelo.formatted(9, "2.000", "2027-01-01T10:00:00")))
                .andExpect(jsonPath("$.resultados[0].situacao").value("ACEITO"));
        // banco recriado: mesmo id, outra operação
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(modelo.formatted(1, "2", "2027-01-02T08:30:00")))
                .andExpect(jsonPath("$.resultados[0].situacao").value("REJEITADO"))
                .andExpect(jsonPath("$.resultados[0].motivo").value(org.hamcrest.Matchers.containsString("NÃO foi aplicado")));
        assertThat(registros("PDV-F", "600")).isEqualTo(1);
    }

    @Test
    void payloadSemCamposObrigatoriosEhRejeitadoSemConsumirAChave() throws Exception {
        String invalido = """
                {"lojaId":1,"dispositivoId":"PDV-B","tipoRegistro":"ESTOQUE_MOVIMENTO",
                 "registros":[{"idOrigem":"200","payload":{"produtoId":1}}]}
                """;
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(invalido))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.resultados[0].situacao").value("REJEITADO"));
        assertThat(registros("PDV-B", "200")).isZero();
        // O PDV corrige e reenvia com o mesmo idOrigem: a chave não foi consumida pela rejeição.
        mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(lote(1, "PDV-B", "200")))
                .andExpect(jsonPath("$.resultados[0].situacao").value("ACEITO"));
        assertThat(registros("PDV-B", "200")).isEqualTo(1);
    }

    @Test
    void usuarioDoErpNaoAcessaOutraEmpresa() throws Exception {
        var usuario = jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L)).authorities(
                new org.springframework.security.core.authority.SimpleGrantedAuthority("SINCRONIZACAO_CONSULTAR"));
        mvc.perform(post(URL).with(usuario).contentType(MediaType.APPLICATION_JSON).content(lote(2, "PDV-E", "500")))
                .andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/sync/lotes")
                        .param("lojaId", "2").with(usuario))
                .andExpect(status().isForbidden());
    }

    @Test
    void clientDeUmaLojaNaoEmpurraDadoDeOutra() throws Exception {
        mvc.perform(post(URL).with(jwt().jwt(j -> j.claim("lojaId", 2L))).contentType(MediaType.APPLICATION_JSON)
                        .content(lote(1, "PDV-C", "300")))
                .andExpect(status().isForbidden());
        assertThat(registros("PDV-C", "300")).isZero();
        mvc.perform(post(URL).with(jwt().jwt(j -> j.claim("lojaId", 1L))).contentType(MediaType.APPLICATION_JSON)
                        .content(lote(1, "PDV-C", "300")))
                .andExpect(status().isCreated());
    }

    @Test
    void entregasSimultaneasDoMesmoLoteRespondemTodasOkSemDuplicar() throws Exception {
        String corpo = lote(1, "PDV-D", "400");
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post(URL).with(jwt()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                        .andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        for (Future<Integer> r : respostas) {
            assertThat(r.get()).isEqualTo(201);
        }
        pool.shutdown();
        assertThat(registros("PDV-D", "400")).isEqualTo(1);
    }
}
