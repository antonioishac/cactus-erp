package br.com.cactusdigital.erp.os.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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

/** Aprovar o orçamento da OS em paralelo: só uma aprovação é aceita (lock na OS). */
@Testcontainers
@SpringBootTest
class AprovarOrcamentoOsIntegrationTest {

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

    private static RequestPostProcessor operador() {
        return jwt().authorities(new SimpleGrantedAuthority("OS_ABRIR"), new SimpleGrantedAuthority("OS_CONSULTAR"));
    }

    @Test
    void aprovacoesSimultaneasDoOrcamentoAceitamApenasUma() throws Exception {
        jdbc.update("INSERT INTO os_status (codigo, nome, situacao, data_criacao, data_atualizacao) VALUES ('AB','Aberta','A',NOW(6),NOW(6))");
        long statusId = jdbc.queryForObject("SELECT MAX(id) FROM os_status", Long.class);
        String criada = mvc.perform(post("/api/v1/os-aberturas").with(operador()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"osStatusId\":%d,\"empresaId\":1,\"clienteId\":1}".formatted(statusId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(criada);
        assertThat(m.find()).isTrue();
        long osId = Long.parseLong(m.group(1));

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/os-aberturas/" + osId + "/aprovar-orcamento").with(operador()))
                        .andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        int aceitas = 0;
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            if (codigo == 200) {
                aceitas++;
            } else {
                assertThat(codigo).as("aprovação rejeitada").isEqualTo(409);
            }
        }
        pool.shutdown();
        assertThat(aceitas).as("aprovações aceitas").isEqualTo(1);
    }
}
