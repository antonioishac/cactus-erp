package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

/** Posse do aparelho: token errado ou outra loja não enxergam nada. */
@Testcontainers
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
class PushIntegrationTest {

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
    @Autowired br.com.cactusdigital.erp.loja.service.PushCampanhaService campanhas;
    MockMvc mvc;

    @Test
    void campanhaSoVaiAQuemConsentiuERespeitaOLimite() {
        String sub = "pushc" + System.nanoTime();
        loja(sub);
        long loja = jdbc.queryForObject("SELECT id FROM loja WHERE subdominio = ?", Long.class, sub);
        for (int aceita = 0; aceita < 2; aceita++) {
            jdbc.update("""
                    INSERT INTO push_dispositivo (loja_id, token, token_hash, plataforma, aceita_marketing, ativo, data_criacao, data_atualizacao)
                    VALUES (?, ?, ?, 'ANDROID', ?, 1, NOW(6), NOW(6))
                    """, loja, "c" + aceita, "h" + aceita, aceita);
        }
        for (int i = 0; i < 2; i++) {
            jdbc.update("""
                    INSERT INTO push_campanha (loja_id, titulo, texto, destino_tipo, segmento, agendada_para, situacao, destinatarios,
                    data_criacao, data_atualizacao) VALUES (?, 'T', 't', 'NENHUM', 'TODOS', '2020-01-01', 'AGENDADA', 0, NOW(6), NOW(6))
                    """, loja);
        }
        var fuso = java.time.ZoneId.of("America/Sao_Paulo");
        campanhas.processar(java.time.ZonedDateTime.now(fuso).withHour(23));
        assertThat(enviadas(loja)).containsOnly(0);
        campanhas.processar(java.time.ZonedDateTime.now(fuso).withHour(12));
        assertThat(enviadas(loja)).containsExactly(1, 0); // a segunda esbarra no limite de 1 por dia
    }

    private java.util.List<Integer> enviadas(long loja) {
        return jdbc.queryForList("SELECT destinatarios FROM push_campanha WHERE loja_id = ? ORDER BY id", Integer.class, loja);
    }

    private String loja(String sub) {
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('L', ?, NOW(6), NOW(6))", sub);
        return "/api/v1/vitrine/" + sub + "/push";
    }

    @Test
    void registraProtegeECentraliza() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String a = loja("pusha" + System.nanoTime());
        String b = loja("pushb" + System.nanoTime());
        String resposta = mvc.perform(post(a + "/dispositivos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"t1\",\"plataforma\":\"ANDROID\",\"aceitaMarketing\":false}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"dispositivoId\":(\\d+)").matcher(resposta);
        assertThat(m.find()).isTrue();
        String id = m.group(1);
        mvc.perform(put(a + "/dispositivos/" + id + "/preferencias").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"t1\",\"aceitaMarketing\":true}")).andExpect(status().isOk());
        jdbc.update("""
                INSERT INTO push_notificacao (dispositivo_id, chave, titulo, texto, destino_tipo, situacao, tentativas, data_criacao, data_atualizacao)
                VALUES (?, 'x', 'T', 't', 'NENHUM', 'PENDENTE', 0, NOW(6), NOW(6))
                """, id);
        mvc.perform(get(a + "/notificacoes").param("dispositivoId", id).param("token", "t1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(a + "/notificacoes").param("dispositivoId", id).param("token", "errado")).andExpect(status().isNotFound());
        mvc.perform(get(b + "/notificacoes").param("dispositivoId", id).param("token", "t1")).andExpect(status().isNotFound());
    }
}
