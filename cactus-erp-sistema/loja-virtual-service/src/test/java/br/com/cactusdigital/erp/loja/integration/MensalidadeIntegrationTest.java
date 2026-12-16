package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Mensalidade da loja de ponta a ponta no MySQL real: geração idempotente, baixa só da plataforma, lojista vê só a sua. */
@Testcontainers
@SpringBootTest
class MensalidadeIntegrationTest {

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
    final String mes = java.time.YearMonth.now().toString();
    long lojaA;
    long lojaB;

    private long inserirLoja(String nome, String email) {
        jdbc.update("INSERT INTO loja (nome, subdominio, email_contato, plano_assinatura, data_criacao, data_atualizacao) "
                + "VALUES (?, ?, ?, 'INTERMEDIARIO', NOW(6), NOW(6))", nome, nome.toLowerCase() + System.nanoTime(), email);
        return jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("DELETE FROM notificacao_loja WHERE mensalidade_id IS NOT NULL");
        jdbc.update("DELETE FROM mensalidade_loja");
        lojaA = inserirLoja("MensA", "a@loja.com");
        lojaB = inserirLoja("MensB", null);
    }

    private RequestPostProcessor staff() {
        return jwt().authorities(new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    private RequestPostProcessor lojistaDaLojaA() {
        return jwt().jwt(j -> j.claim("lojaId", lojaA)).authorities(
                new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    @Test
    void geraUmaVezAvisaSoQuemTemEmailEDaBaixaSoPelaPlataforma() throws Exception {
        mvc.perform(post("/api/v1/mensalidades/gerar").param("competencia", mes).with(lojistaDaLojaA()))
                .andExpect(status().isForbidden());

        long cobraveis = jdbc.queryForObject(
                "SELECT COUNT(*) FROM loja WHERE situacao = 'A' AND situacao_assinatura <> 'CANCELADA'", Long.class);
        long comEmail = jdbc.queryForObject(
                "SELECT COUNT(*) FROM loja WHERE situacao = 'A' AND situacao_assinatura <> 'CANCELADA' AND email_contato IS NOT NULL AND email_contato <> ''",
                Long.class);
        mvc.perform(post("/api/v1/mensalidades/gerar").param("competencia", mes).with(staff()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.geradas").value(cobraveis));
        mvc.perform(post("/api/v1/mensalidades/gerar").param("competencia", mes).with(staff()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.geradas").value(0));

        // só a loja com e-mail de contato recebe o aviso
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM notificacao_loja WHERE mensalidade_id IS NOT NULL AND destinatario = 'a@loja.com'", Long.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notificacao_loja WHERE mensalidade_id IS NOT NULL", Long.class))
                .isEqualTo(comEmail);

        // lojista só enxerga a própria
        mvc.perform(get("/api/v1/mensalidades").with(lojistaDaLojaA()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.conteudo.length()").value(1))
                .andExpect(jsonPath("$.conteudo[0].lojaId").value(lojaA))
                .andExpect(jsonPath("$.conteudo[0].valor").value(199.00))
                .andExpect(jsonPath("$.conteudo[0].vencimento").value(mes + "-10"));
        mvc.perform(get("/api/v1/mensalidades").param("lojaId", String.valueOf(lojaB)).with(lojistaDaLojaA()))
                .andExpect(status().isForbidden());

        long id = jdbc.queryForObject("SELECT id FROM mensalidade_loja WHERE loja_id = ?", Long.class, lojaA);
        mvc.perform(patch("/api/v1/mensalidades/" + id + "/pagamento").with(lojistaDaLojaA())).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/mensalidades/" + id + "/pagamento").param("dataPagamento", java.time.LocalDate.now().toString()).with(staff()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacaoCobranca").value("PAGA"))
                .andExpect(jsonPath("$.dataPagamento").value(java.time.LocalDate.now().toString()));
        mvc.perform(patch("/api/v1/mensalidades/" + id + "/cancelamento").with(staff())).andExpect(status().isUnprocessableEntity());
    }
}
