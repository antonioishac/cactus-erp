package br.com.cactusdigital.erp.vendas.integration;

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
                .authorities(new SimpleGrantedAuthority("VENDAS_CONSULTAR"));
    }

    @Test
    void orcamentoSoApareceNaEmpresaQueEmitiuEGeraPropostaPdf() throws Exception {
        long condicao = criar("/api/v1/condicoes-pagamento", "{\"nome\":\"A vista\",\"situacao\":\"ATIVO\"}");
        long vendedor = criar("/api/v1/vendedores", "{\"colaboradorId\":1,\"situacao\":\"ATIVO\"}");
        long id = criar("/api/v1/orcamentos",
                "{\"condicoesPagamentoId\":%d,\"vendedorId\":%d,\"clienteId\":1}".formatted(condicao, vendedor));
        criar("/api/v1/orcamentos/" + id + "/itens", "{\"produtoId\":1,\"quantidade\":2,\"valorUnitario\":10}");

        byte[] pdf = mvc.perform(get("/api/v1/orcamentos/" + id + "/pdf").with(usuario(1L)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");
        mvc.perform(get("/api/v1/orcamentos/" + id).with(usuario(2L))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/orcamentos/" + id + "/pdf").with(usuario(2L))).andExpect(status().isNotFound());
    }

    private static RequestPostProcessor usuario(long empresaId) {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", empresaId)).authorities(
                new SimpleGrantedAuthority("VENDAS_CONSULTAR"), new SimpleGrantedAuthority("VENDAS_ORCAR"),
                new SimpleGrantedAuthority("VENDAS_CONFIGURAR"), new SimpleGrantedAuthority("VENDAS_GERENCIAR"));
    }

    private long criar(String url, String corpo) throws Exception {
        String resposta = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                        .with(usuario(1L)).contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        var id = java.util.regex.Pattern.compile("\"id\":(\\d+)").matcher(resposta);
        assertThat(id.find()).isTrue();
        return Long.parseLong(id.group(1));
    }

    @Test
    void outraEmpresaNegada() throws Exception {
        mvc.perform(get("/api/v1/vendas-pdv").param("empresaId", "2").with(usuarioDaEmpresa1())).andExpect(status().isForbidden());
        int propria = mvc.perform(get("/api/v1/vendas-pdv").param("empresaId", "1").with(usuarioDaEmpresa1()))
                .andReturn().getResponse().getStatus();
        assertThat(propria).isNotEqualTo(403);
    }
}
