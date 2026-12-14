package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.service.NotificacaoPedidoService;
import java.util.regex.Pattern;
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

/** Acesso do comprador por link: uso único, validade, isolamento entre lojas e nada revelado sobre o e-mail. */
@Testcontainers
@SpringBootTest
class ContaClienteIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("cactus.loja.notificacao.dispatch-delay-ms", () -> "3600000");
    }

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    @Autowired NotificacaoPedidoService notificacoes;
    MockMvc mvc;
    String sub;
    String outra;
    String email;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("DELETE FROM notificacao_loja");
        sub = "conta" + System.nanoTime();
        outra = "outra" + System.nanoTime();
        email = sub + "@x.com";
        long loja = loja(sub);
        loja(outra);
        jdbc.update("INSERT INTO cliente_loja (loja_id, nome, email, data_criacao, data_atualizacao) VALUES (?, 'Ana', ?, NOW(6), NOW(6))",
                loja, email);
        jdbc.update("""
                INSERT INTO pedido (loja_id, cliente_loja_id, carrinho_id, forma_pagamento, valor_subtotal, valor_total, situacao,
                                    data_criacao, data_atualizacao)
                VALUES (?, ?, NULL, 'PIX', 10, 10, 'ENVIADO', NOW(6), NOW(6))
                """, loja, jdbc.queryForObject("SELECT MAX(id) FROM cliente_loja", Long.class));
    }

    private long loja(String subdominio) {
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('L', ?, NOW(6), NOW(6))", subdominio);
        return jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
    }

    private void pedir(String subdominio, String para) throws Exception {
        mvc.perform(post("/api/v1/vitrine/{s}/acesso", subdominio)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + para + "\"}"))
                .andExpect(status().isAccepted());
    }

    private int mensagens() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM notificacao_loja", Integer.class);
    }

    private String tokenEnviado() {
        String corpo = jdbc.queryForObject("SELECT corpo FROM notificacao_loja ORDER BY id DESC LIMIT 1", String.class);
        var m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(corpo);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private org.springframework.test.web.servlet.ResultActions confirmar(String subdominio, String token) throws Exception {
        return mvc.perform(post("/api/v1/vitrine/{s}/acesso/confirmar", subdominio)
                .contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"" + token + "\"}"));
    }

    private String entrar() throws Exception {
        pedir(sub, email);
        String corpo = confirmar(sub, tokenEnviado()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return corpo.replaceAll(".*\"sessao\":\"([^\"]+)\".*", "$1");
    }

    @Test
    void linkDaSessaoEMostraOsPedidosAteSair() throws Exception {
        String sessao = entrar();
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(jsonPath("$.conteudo", hasSize(1)))
                .andExpect(jsonPath("$.conteudo[0].situacao", is("ENVIADO")));
        mvc.perform(post("/api/v1/vitrine/{s}/sair", sub).header("X-Sessao-Cliente", sessao)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void linkValeUmaVezSoNaPropriaLojaEDentroDoPrazo() throws Exception {
        pedir(sub, email);
        String token = tokenEnviado();
        confirmar(outra, token).andExpect(status().isUnprocessableContent());
        confirmar(sub, token).andExpect(status().isOk());
        confirmar(sub, token).andExpect(status().isUnprocessableContent());

        pedir(sub, email);
        String vencido = tokenEnviado();
        jdbc.update("UPDATE acesso_cliente SET expira_em = NOW(6) - INTERVAL 1 DAY WHERE encerrado_em IS NULL");
        confirmar(sub, vencido).andExpect(status().isUnprocessableContent());
    }

    @Test
    void sessaoDeUmaLojaNaoValeEmOutra() throws Exception {
        String sessao = entrar();
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", outra).header("X-Sessao-Cliente", sessao))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub)).andExpect(status().isUnprocessableContent());
    }

    @Test
    void emailDesconhecidoRespondeIgualENaoEnviaEHaLimiteDeLinks() throws Exception {
        pedir(sub, "ninguem@x.com");
        pedir(outra, email);
        assertThat(mensagens()).isZero();
        for (int i = 0; i < 5; i++) {
            pedir(sub, email);
        }
        assertThat(mensagens()).isEqualTo(3);
    }

    @Test
    void linkSomeDaOutboxDepoisDeEnviado() throws Exception {
        pedir(sub, email);
        notificacoes.despachar();
        assertThat(jdbc.queryForObject("SELECT corpo FROM notificacao_loja", String.class)).doesNotContain("token=");
    }
}
