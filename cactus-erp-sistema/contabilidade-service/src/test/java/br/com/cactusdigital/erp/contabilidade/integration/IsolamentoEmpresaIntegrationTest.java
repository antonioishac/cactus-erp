package br.com.cactusdigital.erp.contabilidade.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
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
import org.springframework.jdbc.core.JdbcTemplate;

/** Usuário da empresa 1 não acessa a empresa 2. */
@Testcontainers
@SpringBootTest
class IsolamentoEmpresaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;
    MockMvc mvc;

    @BeforeEach
    void prepararMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static RequestPostProcessor usuarioDaEmpresa1() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("CONTABIL_CONSULTAR"));
    }

    @Test
    void outraEmpresaNegada() throws Exception {
        mvc.perform(get("/api/v1/centros-custo/todos").param("empresaId", "2").with(usuarioDaEmpresa1())).andExpect(status().isForbidden());
        int propria = mvc.perform(get("/api/v1/centros-custo/todos").param("empresaId", "1").with(usuarioDaEmpresa1()))
                .andReturn().getResponse().getStatus();
        assertThat(propria).isNotEqualTo(403);
    }

    @Autowired JdbcTemplate jdbc;

    @Test
    void registroDeOutraEmpresaNaoEEncontradoPorId() throws Exception {
        jdbc.update("insert into centro_custo (empresa_id, codigo, nome, situacao, data_criacao, data_atualizacao) "
                + "values (2, 'X', 'Alheio', 'A', now(), now())");
        Long id = jdbc.queryForObject("select id from centro_custo where empresa_id = 2", Long.class);

        mvc.perform(get("/api/v1/centros-custo/" + id).with(usuarioDaEmpresa1())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/centros-custo/" + id).with(jwt()
                .authorities(new SimpleGrantedAuthority("CONTABIL_CONSULTAR")))).andExpect(status().isOk());
    }
}
