package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** Painel do lojista: token com claim lojaId só enxerga e altera a própria loja; staff (sem claim) vê todas. */
@Testcontainers
@SpringBootTest
class IsolamentoLojaIntegrationTest {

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
    long lojaA;
    long lojaB;
    long categoriaA;
    long categoriaB;
    long pedidoB;
    long cupomB;

    private long inserirLoja(String nome) {
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES (?, ?, NOW(6), NOW(6))",
                nome, nome.toLowerCase() + System.nanoTime());
        return jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
    }

    private long inserirCategoria(long loja) {
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", loja);
        return jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        lojaA = inserirLoja("IsoA");
        lojaB = inserirLoja("IsoB");
        categoriaA = inserirCategoria(lojaA);
        categoriaB = inserirCategoria(lojaB);
        jdbc.update("""
                INSERT INTO cliente_loja (loja_id, nome, email, data_criacao, data_atualizacao) VALUES (?, 'Cli', ?, NOW(6), NOW(6))
                """, lojaB, "iso" + System.nanoTime() + "@x.com");
        long cliente = jdbc.queryForObject("SELECT MAX(id) FROM cliente_loja", Long.class);
        jdbc.update("""
                INSERT INTO pedido (loja_id, cliente_loja_id, carrinho_id, forma_pagamento, valor_subtotal, valor_total, situacao,
                                    data_criacao, data_atualizacao)
                VALUES (?, ?, NULL, 'PIX', 10, 10, 'AGUARDANDO_PAGAMENTO', NOW(6), NOW(6))
                """, lojaB, cliente);
        pedidoB = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        jdbc.update("INSERT INTO cupom_loja (loja_id, codigo, tipo, valor, data_criacao, data_atualizacao) VALUES (?, ?, 'PERCENTUAL', 10, NOW(6), NOW(6))",
                lojaB, "ISO" + System.nanoTime());
        cupomB = jdbc.queryForObject("SELECT MAX(id) FROM cupom_loja", Long.class);
    }

    private RequestPostProcessor lojistaDaLojaA() {
        return jwt().jwt(j -> j.claim("lojaId", lojaA)).authorities(
                new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    private RequestPostProcessor staff() {
        return jwt().authorities(new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }

    @Test
    void lojistaNaoLePedidoNemAlteraRecursosDeOutraLoja() throws Exception {
        mvc.perform(get("/api/v1/pedidos/" + pedidoB).with(lojistaDaLojaA())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/pedidos/" + pedidoB + "/cancelar").with(lojistaDaLojaA())
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"x\"}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/lojas/" + lojaB).with(lojistaDaLojaA())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/categorias-loja").param("lojaId", String.valueOf(lojaB)).with(lojistaDaLojaA()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/categorias-loja/" + categoriaB).with(lojistaDaLojaA())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/cupons").with(lojistaDaLojaA()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaB + ",\"codigo\":\"HACK\",\"tipo\":\"PERCENTUAL\",\"valor\":50}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/lojas").with(lojistaDaLojaA()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Nova\",\"subdominio\":\"nova" + System.nanoTime() + "\"}")).andExpect(status().isForbidden());
    }

    @Test
    void listagensDoLojistaVemSoDaLojaDele() throws Exception {
        String json = mvc.perform(get("/api/v1/categorias-loja").with(lojistaDaLojaA())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(json).contains("\"id\":" + categoriaA).doesNotContain("\"id\":" + categoriaB);

        String pedidos = mvc.perform(get("/api/v1/pedidos").with(lojistaDaLojaA())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(pedidos).doesNotContain("\"id\":" + pedidoB);

        String lojas = mvc.perform(get("/api/v1/lojas").with(lojistaDaLojaA())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(lojas).contains("\"id\":" + lojaA).doesNotContain("\"id\":" + lojaB);
    }

    @Test
    void lojistaOperaNormalmenteNaPropriaLojaEStaffVeTudo() throws Exception {
        mvc.perform(get("/api/v1/categorias-loja/" + categoriaA).with(lojistaDaLojaA())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/cupons").with(lojistaDaLojaA()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaA + ",\"codigo\":\"MEU" + System.nanoTime() + "\",\"tipo\":\"PERCENTUAL\",\"valor\":10}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/v1/pedidos/" + pedidoB).with(staff())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/categorias-loja/" + categoriaB).with(staff())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/lojas/" + lojaB).with(staff())).andExpect(status().isOk());
    }
}
