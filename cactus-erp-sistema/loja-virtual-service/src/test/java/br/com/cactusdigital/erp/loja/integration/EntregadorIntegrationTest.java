package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Atribuição, link do entregador, código de entrega, acerto e isolamento entre lojas. */
@Testcontainers
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
class EntregadorIntegrationTest {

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
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, empresa_id, cliente_erp_id, data_criacao, data_atualizacao) VALUES ('Loja En', ?, 1, 1, NOW(6), NOW(6))", "en" + sufixo);
        lojaId = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, categoria);
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 50.00, 10, '61091000', NOW(6), NOW(6))
                """, produto, "SKU" + sufixo);
        varianteId = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    @Test
    void entregadorEntregaComCodigoEFazAcerto() throws Exception {
        String carrinho = campo(corpo(json(post("/api/v1/carrinhos"), "{\"lojaId\":" + lojaId + "}"), 201), "token");
        corpo(json(post("/api/v1/carrinhos/" + carrinho + "/itens"),
                "{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":2}"), 201);
        jdbc.update("INSERT INTO loja_config_pagamento (loja_id, na_entrega_ativo, data_criacao, data_atualizacao) VALUES (?, 1, NOW(6), NOW(6))", lojaId);
        corpo(json(post("/api/v1/carrinhos/" + carrinho + "/finalizar-compra"),
                "{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"DINHEIRO\"}"), 201);
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        String entregador = campo(corpo(json(post("/api/v1/entregadores").with(lojista(lojaId)), "{\"nome\":\"Ze\"}"), 201), "id");

        // outra loja não alcança o entregador nem o pedido
        corpo(post("/api/v1/entregadores/" + entregador + "/link").with(lojista(lojaId + 999)), 403);
        corpo(json(put("/api/v1/pedidos/" + pedido + "/entregador").with(lojista(lojaId + 999)), "{\"entregadorId\":null}"), 403);

        corpo(json(put("/api/v1/pedidos/" + pedido + "/entregador").with(lojista(lojaId)), "{\"entregadorId\":" + entregador + "}"), 200);
        String base = "/api/v1/entregas/" + campo(corpo(post("/api/v1/entregadores/" + entregador + "/link").with(lojista(lojaId)), 200), "token");
        assertThat(corpo(get(base), 200)).contains("\"pedidoId\":" + pedido).doesNotContain("codigo");

        corpo(post(base + "/pedidos/" + pedido + "/saiu"), 204);
        String acompanhamento = corpo(get("/api/v1/carrinhos/" + carrinho + "/acompanhamento"), 200);
        assertThat(acompanhamento).contains("\"entregadorNome\":\"Ze\"");
        String codigo = campo(acompanhamento, "codigoEntrega");
        String errado = codigo.equals("0000") ? "1111" : "0000";
        corpo(json(post(base + "/pedidos/" + pedido + "/entregue"), "{\"codigo\":\"" + errado + "\"}"), 409);
        assertThat(jdbc.queryForObject("SELECT tentativas_codigo FROM pedido WHERE id = ?", Integer.class, pedido)).isEqualTo(1);
        corpo(json(post(base + "/pedidos/" + pedido + "/entregue"), "{\"codigo\":\"" + codigo + "\"}"), 204);

        assertThat(corpo(get("/api/v1/entregadores/" + entregador + "/acerto").with(lojista(lojaId)), 200)).contains("\"pedidoId\":" + pedido);
        String fechar = "{\"pedidoIds\":[" + pedido + "],\"contaBancariaId\":7,\"contaTaxaId\":8}";
        jdbc.update("UPDATE pedido SET valor_frete = 6 WHERE id = ?", pedido);
        corpo(json(post("/api/v1/entregadores/" + entregador + "/acerto").with(lojista(lojaId)), fechar), 200);
        corpo(json(post("/api/v1/entregadores/" + entregador + "/acerto").with(lojista(lojaId)), fechar), 409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM integracao_financeira WHERE pedido_id = ? AND tipo = 'BAIXAR' AND conta_bancaria_id = 7",
                Integer.class, pedido)).isEqualTo(1);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM integracao_financeira WHERE pedido_id = ? AND tipo = 'TAXA_ENTREGADOR' AND conta_bancaria_id = 8",
                Integer.class, pedido)).isEqualTo(1);

        corpo(delete("/api/v1/entregadores/" + entregador + "/link").with(lojista(lojaId)), 204);
        corpo(get(base), 404);
    }

    private static String campo(String json, String nome) {
        Matcher m = Pattern.compile("\"" + nome + "\":\"?([^\",}]+)").matcher(json);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private String corpo(RequestBuilder r, int esperado) throws Exception {
        return mvc.perform(r).andExpect(status().is(esperado)).andReturn().getResponse().getContentAsString();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder r, String corpo) {
        return r.contentType(MediaType.APPLICATION_JSON).content(corpo);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor lojista(long loja) {
        return jwt().jwt(j -> j.claim("lojaId", loja)).authorities(
                new SimpleGrantedAuthority("LOJA_CONSULTAR"), new SimpleGrantedAuthority("LOJA_GERENCIAR"));
    }
}
