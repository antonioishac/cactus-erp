package br.com.cactusdigital.erp.mobile.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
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
import br.com.cactusdigital.erp.mobile.service.AlertaRetencaoAgendamento;

/** Histórico de alertas contra MySQL real: ciclo novo → resolvido → reaberto, isolamento por empresa e leitura por usuário. */
@Testcontainers
@SpringBootTest
class AlertaHistoricoIntegrationTest {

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
    @Autowired AlertaRetencaoAgendamento retencao;
    MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("DELETE FROM alerta_leitura");
        jdbc.update("DELETE FROM alerta_historico");
    }

    private static RequestPostProcessor usuario(long empresaId, long usuarioId) {
        return jwt().jwt(j -> j.claim("empresaId", empresaId).claim("usuarioId", usuarioId).claim("login", "u" + usuarioId));
    }

    private static String corpo(String tipos, String itens) {
        return "{\"tiposAvaliados\":" + tipos + ",\"itens\":" + itens + "}";
    }

    private static String item(String tipo, String chave) {
        return "{\"tipo\":\"" + tipo + "\",\"chave\":\"" + chave + "\",\"titulo\":\"Título " + chave + "\",\"grave\":true}";
    }

    private void sincronizar(RequestPostProcessor quem, String tipos, String itens) throws Exception {
        mvc.perform(post("/api/v1/alertas/sincronizar").with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo(tipos, itens)))
                .andExpect(status().isOk());
    }

    @Test
    void cicloNovoResolvidoEReaberto() throws Exception {
        var u = usuario(1, 10);
        sincronizar(u, "[\"ESTOQUE\"]", "[" + item("ESTOQUE", "a") + "," + item("ESTOQUE", "b") + "]");
        mvc.perform(get("/api/v1/alertas").with(u)).andExpect(status().isOk()).andExpect(jsonPath("$.totalRegistros").value(2));

        // "b" sumiu: resolvido; some da lista ativa, mas aparece com incluirResolvidos
        sincronizar(u, "[\"ESTOQUE\"]", "[" + item("ESTOQUE", "a") + "]");
        mvc.perform(get("/api/v1/alertas").with(u)).andExpect(jsonPath("$.totalRegistros").value(1));
        mvc.perform(get("/api/v1/alertas?incluirResolvidos=true").with(u)).andExpect(jsonPath("$.totalRegistros").value(2));

        // tipo que o usuário não avaliou nunca é resolvido por ele
        sincronizar(u, "[\"FINANCEIRO\"]", "[]");
        mvc.perform(get("/api/v1/alertas").with(u)).andExpect(jsonPath("$.totalRegistros").value(1));

        // "b" volta: reaberto, sem duplicar a linha
        sincronizar(u, "[\"ESTOQUE\"]", "[" + item("ESTOQUE", "a") + "," + item("ESTOQUE", "b") + "]");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM alerta_historico", Integer.class)).isEqualTo(2);
        mvc.perform(get("/api/v1/alertas").with(u)).andExpect(jsonPath("$.totalRegistros").value(2));
    }

    @Test
    void empresaNaoEnxergaAlertaDeOutra() throws Exception {
        sincronizar(usuario(1, 10), "[\"ESTOQUE\"]", "[" + item("ESTOQUE", "a") + "]");
        sincronizar(usuario(2, 20), "[\"ESTOQUE\"]", "[]");
        mvc.perform(get("/api/v1/alertas").with(usuario(2, 20))).andExpect(jsonPath("$.totalRegistros").value(0));
        // a "resolução" da empresa 2 não mexe no alerta da empresa 1
        mvc.perform(get("/api/v1/alertas").with(usuario(1, 10))).andExpect(jsonPath("$.totalRegistros").value(1));
        Long id = jdbc.queryForObject("SELECT id FROM alerta_historico", Long.class);
        mvc.perform(patch("/api/v1/alertas/" + id + "/leitura").with(usuario(2, 20))).andExpect(status().isNotFound());
    }

    @Test
    void leituraEPorUsuarioEReaparecerZeraALeitura() throws Exception {
        var ana = usuario(1, 10);
        var bia = usuario(1, 11);
        sincronizar(ana, "[\"ESTOQUE\"]", "[" + item("ESTOQUE", "a") + "]");
        Long id = jdbc.queryForObject("SELECT id FROM alerta_historico", Long.class);

        mvc.perform(patch("/api/v1/alertas/" + id + "/leitura").with(ana)).andExpect(status().isOk()).andExpect(jsonPath("$.lido").value(true));
        mvc.perform(patch("/api/v1/alertas/" + id + "/leitura").with(ana)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM alerta_leitura", Integer.class)).isEqualTo(1);
        mvc.perform(get("/api/v1/alertas").with(ana)).andExpect(jsonPath("$.conteudo[0].lido").value(true));
        mvc.perform(get("/api/v1/alertas").with(bia)).andExpect(jsonPath("$.conteudo[0].lido").value(false));

        sincronizar(ana, "[\"ESTOQUE\"]", "[]");
        sincronizar(ana, "[\"ESTOQUE\"]", "[" + item("ESTOQUE", "a") + "]");
        mvc.perform(get("/api/v1/alertas").with(ana)).andExpect(jsonPath("$.conteudo[0].lido").value(false));
    }

    @Test
    void retencaoApagaSoOsAntigosEAsLeiturasVaoJunto() throws Exception {
        var u = usuario(1, 10);
        sincronizar(u, "[\"ESTOQUE\"]", "[" + item("ESTOQUE", "velho") + "," + item("ESTOQUE", "novo") + "]");
        Long velho = jdbc.queryForObject("SELECT id FROM alerta_historico WHERE chave = 'velho'", Long.class);
        mvc.perform(patch("/api/v1/alertas/" + velho + "/leitura").with(u)).andExpect(status().isOk());
        jdbc.update("UPDATE alerta_historico SET ultima_ocorrencia = ? WHERE id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(200L * 86400)), velho);

        retencao.apagarAntigos();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM alerta_historico", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM alerta_leitura", Integer.class)).isZero();
    }

    @Test
    void semEmpresaNoTokenRecusa() throws Exception {
        mvc.perform(post("/api/v1/alertas/sincronizar")
                        .with(jwt().jwt(j -> j.claim("usuarioId", 1L)))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo("[]", "[]")))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/alertas")).andExpect(status().isUnauthorized());
    }
}
