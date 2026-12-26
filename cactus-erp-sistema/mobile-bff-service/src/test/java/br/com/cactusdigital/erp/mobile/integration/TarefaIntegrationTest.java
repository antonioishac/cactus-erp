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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.Arrays;

/** Criar, concluir com código e foto, permissões e isolamento por empresa, contra MySQL real. */
@Testcontainers
@SpringBootTest
class TarefaIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired WebApplicationContext contexto;

    private static RequestPostProcessor usuario(long empresaId, long usuarioId, String... permissoes) {
        return jwt().jwt(j -> j.claim("empresaId", empresaId).claim("usuarioId", usuarioId))
                .authorities(Arrays.stream(permissoes).map(SimpleGrantedAuthority::new).toArray(SimpleGrantedAuthority[]::new));
    }

    @Test
    void criaEConcluiComCodigoEFoto() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        var gerente = usuario(1, 1, "ESTOQUE_GERENCIAR", "ESTOQUE_CONSULTAR");
        var repositor = usuario(1, 10, "ESTOQUE_CONSULTAR");
        String nova = "{\"tipo\":\"REPOR\",\"titulo\":\"Repor cafe\",\"codigos\":[\"789\"],\"responsavelId\":10}";

        mvc.perform(post("/api/v1/tarefas").with(repositor).contentType(MediaType.APPLICATION_JSON).content(nova))
                .andExpect(status().isForbidden());
        var corpo = mvc.perform(post("/api/v1/tarefas").with(gerente).contentType(MediaType.APPLICATION_JSON).content(nova))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String url = "/api/v1/tarefas/" + corpo.replaceAll(".*\"id\":(\\d+).*", "$1");

        mvc.perform(get("/api/v1/tarefas").with(usuario(1, 11, "ESTOQUE_CONSULTAR"))).andExpect(jsonPath("$.totalRegistros").value(0));
        mvc.perform(patch(url + "/conclusao").with(usuario(2, 10, "ESTOQUE_CONSULTAR"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isNotFound());
        mvc.perform(patch(url + "/conclusao").with(repositor).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigoLido\":\"111\"}")).andExpect(status().is(422));
        mvc.perform(patch(url + "/conclusao").with(repositor).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigoLido\":\"789\",\"fotoBase64\":\"data:image/jpeg;base64,/9j/4AAQ\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.temFoto").value(true));
        mvc.perform(get(url + "/foto").with(repositor)).andExpect(status().isOk());
        mvc.perform(patch(url + "/cancelamento").with(gerente)).andExpect(status().isConflict());
    }
}
