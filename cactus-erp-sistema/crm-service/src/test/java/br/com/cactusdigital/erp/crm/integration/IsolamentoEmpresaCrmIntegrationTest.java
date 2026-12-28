package br.com.cactusdigital.erp.crm.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Pattern;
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

@Testcontainers
@SpringBootTest
class IsolamentoEmpresaCrmIntegrationTest {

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

    @Test
    void cadaEmpresaVeSoOSeuEOLegadoSoOGerente() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("INSERT INTO estagio_funil (nome, ordem, tipo_encerramento, situacao, data_criacao, data_atualizacao) "
                + "VALUES ('Isolamento',1,'ABERTO','A',NOW(6),NOW(6))");
        long estagio = jdbc.queryForObject("SELECT MAX(id) FROM estagio_funil", Long.class);
        long lead = criar(mvc, "/api/v1/leads", "{\"nome\":\"Da empresa 1\"}");
        long oportunidade = criar(mvc, "/api/v1/oportunidades",
                "{\"nome\":\"Venda\",\"leadId\":%d,\"estagioFunilId\":%d}".formatted(lead, estagio));
        criar(mvc, "/api/v1/atividades",
                "{\"oportunidadeId\":%d,\"tipo\":\"LIGACAO\",\"dataHora\":\"2030-01-01T10:00:00Z\"}".formatted(oportunidade));
        criar(mvc, "/api/v1/interacoes", "{\"leadId\":%d,\"tipo\":\"NOTA\",\"descricao\":\"x\"}".formatted(lead));

        for (String url : new String[] {"/api/v1/leads", "/api/v1/oportunidades", "/api/v1/atividades", "/api/v1/interacoes"}) {
            mvc.perform(get(url).with(usuario(1L))).andExpect(jsonPath("$.conteudo.length()").value(1));
            mvc.perform(get(url).with(usuario(2L, "CRM_GERENCIAR"))).andExpect(jsonPath("$.conteudo.length()").value(0));
        }
        mvc.perform(get("/api/v1/leads/" + lead).with(usuario(2L))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/oportunidades/" + oportunidade).with(usuario(2L))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/relatorios/funil-oportunidades").with(usuario(2L))).andExpect(jsonPath("$.length()").value(0));

        jdbc.update("UPDATE crm_lead SET empresa_id = NULL WHERE id = ?", lead);
        mvc.perform(get("/api/v1/leads/" + lead).with(usuario(1L))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/leads/" + lead).with(usuario(2L, "CRM_GERENCIAR"))).andExpect(status().isOk());
    }

    private static RequestPostProcessor usuario(long empresaId, String... extras) {
        var papeis = new java.util.ArrayList<>(java.util.List.of(
                new SimpleGrantedAuthority("CRM_CONSULTAR"), new SimpleGrantedAuthority("CRM_PROSPECTAR")));
        for (String extra : extras) {
            papeis.add(new SimpleGrantedAuthority(extra));
        }
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", empresaId))
                .authorities(papeis.toArray(SimpleGrantedAuthority[]::new));
    }

    private static long criar(MockMvc mvc, String url, String corpo) throws Exception {
        String resposta = mvc.perform(post(url).with(usuario(1L)).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var id = Pattern.compile("\"id\":(\\d+)").matcher(resposta);
        assertThat(id.find()).isTrue();
        return Long.parseLong(id.group(1));
    }
}
