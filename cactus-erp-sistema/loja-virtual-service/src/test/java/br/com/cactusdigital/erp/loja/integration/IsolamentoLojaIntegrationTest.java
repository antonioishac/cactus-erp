package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

    @Test
    void usuarioDoErpNaoAcessaLojaDeOutraEmpresa() throws Exception {
        jdbc.update("UPDATE loja SET empresa_id = 2 WHERE id = ?", lojaB);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/lojas/" + lojaB)
                        .with(jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                                .authorities(new SimpleGrantedAuthority("LOJA_CONSULTAR"))))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void caixaNaoLePedidosNemOfertasDeOutraEmpresa() throws Exception {
        var caixa = jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("LOJA_PDV_OPERAR"));
        for (String rota : new String[] {"pdv-pedidos", "pdv-ofertas", "pdv-opcoes"}) {
            mvc.perform(get("/api/v1/" + rota).param("empresaId", "2").with(caixa)).andExpect(status().isForbidden());
            mvc.perform(get("/api/v1/" + rota).param("empresaId", "1").with(caixa)).andExpect(status().isOk());
        }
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
    void analyticsSomaSoVendasDaLojaPedida() throws Exception {
        jdbc.update("UPDATE pedido SET situacao = 'PAGO', data_pagamento = NOW(6) WHERE id = ?", pedidoB);
        jdbc.update("""
                INSERT INTO item_pedido (pedido_id, variante_produto_loja_id, sku_snapshot, nome_snapshot, quantidade,
                                         preco_unitario, valor_total, data_criacao, data_atualizacao)
                VALUES (?, 1, 'SKU1', 'Caneca', 2, 5, 10, NOW(6), NOW(6))
                """, pedidoB);

        mvc.perform(get("/api/v1/lojas/" + lojaB + "/analytics").with(staff()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pedidosPagos").value(1))
                .andExpect(jsonPath("$.faturamento").value(10.0))
                .andExpect(jsonPath("$.porDia.length()").value(1))
                .andExpect(jsonPath("$.maisVendidos[0].sku").value("SKU1"));
        mvc.perform(get("/api/v1/lojas/" + lojaA + "/analytics").with(lojistaDaLojaA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pedidosPagos").value(0))
                .andExpect(jsonPath("$.maisVendidos.length()").value(0));
        mvc.perform(get("/api/v1/lojas/" + lojaB + "/analytics").with(lojistaDaLojaA())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/lojas/" + lojaA + "/analytics").param("de", "2026-02-01").param("ate", "2026-01-01")
                .with(staff())).andExpect(status().isUnprocessableEntity());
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

    @Test
    void lojistaEditaDadosDaLojaMasNaoEmpresaSubdominioNemPlano() throws Exception {
        jdbc.update("UPDATE loja SET empresa_id = 7, subdominio = 'fixa-a', plano_assinatura = 'BASICO' WHERE id = ?", lojaA);
        String corpo = "{\"nome\":\"Nome Novo\",\"empresaId\":99,\"subdominio\":\"trocada-a\",\"planoAssinatura\":\"PREMIUM\"}";
        mvc.perform(put("/api/v1/lojas/" + lojaA).with(lojistaDaLojaA()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk());
        var linha = jdbc.queryForMap("SELECT nome, empresa_id, subdominio, plano_assinatura FROM loja WHERE id = ?", lojaA);
        org.assertj.core.api.Assertions.assertThat(linha.get("nome")).isEqualTo("Nome Novo");
        org.assertj.core.api.Assertions.assertThat(((Number) linha.get("empresa_id")).longValue()).isEqualTo(7L);
        org.assertj.core.api.Assertions.assertThat(linha.get("subdominio")).isEqualTo("fixa-a");
        org.assertj.core.api.Assertions.assertThat(linha.get("plano_assinatura")).isEqualTo("BASICO");

        mvc.perform(put("/api/v1/lojas/" + lojaA).with(staff()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject("SELECT subdominio FROM loja WHERE id = ?", String.class, lojaA))
                .isEqualTo("trocada-a");
    }

    @Test
    void planoBasicoRecusaProdutoAlemDoLimiteEPremiumNao() throws Exception {
        for (int i = 0; i < 200; i++) {
            jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                    lojaA, categoriaA);
        }
        String corpo = "{\"lojaId\":" + lojaA + ",\"categoriaLojaId\":" + categoriaA + ",\"nome\":\"Mais um\"}";
        mvc.perform(get("/api/v1/lojas/" + lojaA + "/uso-plano").with(lojistaDaLojaA()))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.limiteProdutos").value(200))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.produtos").value(200));
        mvc.perform(get("/api/v1/lojas/" + lojaB + "/uso-plano").with(lojistaDaLojaA())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/produtos-loja").with(lojistaDaLojaA()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableEntity());
        jdbc.update("UPDATE loja SET plano_assinatura = 'PREMIUM' WHERE id = ?", lojaA);
        mvc.perform(post("/api/v1/produtos-loja").with(lojistaDaLojaA()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated());
    }
}
