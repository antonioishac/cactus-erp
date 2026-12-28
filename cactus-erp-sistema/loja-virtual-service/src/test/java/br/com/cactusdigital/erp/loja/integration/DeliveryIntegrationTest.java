package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.regex.Matcher;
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

/** Taxa por bairro e pedido mínimo, calculados no servidor. */
@Testcontainers
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
class DeliveryIntegrationTest {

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
    @Autowired br.com.cactusdigital.erp.loja.service.PushService pushService;
    @Autowired br.com.cactusdigital.erp.loja.repository.PedidoRepository pedidos;
    @Autowired org.springframework.transaction.PlatformTransactionManager transacoes;
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Fr', ?, NOW(6), NOW(6))", "fr" + sufixo);
        lojaId = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, categoria);
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        // Sem peso cadastrado: o frete assume 0,300 kg por unidade.
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 50.00, 10, '61091000', NOW(6), NOW(6))
                """, produto, "SKU" + sufixo);
        varianteId = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    private String carrinhoComDuasUnidades() throws Exception {
        String carrinho = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(carrinho);
        assertThat(m.find()).isTrue();
        String token = m.group(1);
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":2}")).andExpect(status().isCreated());
        return token;
    }

    private org.springframework.test.web.servlet.ResultActions finalizar(String token, String cep, String servico) throws Exception {
        String corpo = "{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\""
                + (cep != null ? ",\"cepEntrega\":\"" + cep + "\"" : "")
                + (servico != null ? ",\"servicoFrete\":\"" + servico + "\"" : "") + "}";
        return mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private org.springframework.test.web.servlet.ResultActions comprar(String token, String extra) throws Exception {
        return mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\"" + extra + "}"));
    }

    private void configurar(String minimo) {
        jdbc.update("""
                INSERT INTO loja_entrega (loja_id, pedido_minimo, tempo_entrega_min, somente_bairro, bairros_json, data_criacao, data_atualizacao)
                VALUES (?, ?, 40, 1, '[{"bairro":"São João","taxa":7.5,"tempoMinutos":25}]', NOW(6), NOW(6))
                """, lojaId, minimo);
    }

    @Test
    void vitrineOrdenaEFiltraPeloPrecoDoHorario() throws Exception {
        long categoria = jdbc.queryForObject("SELECT categoria_loja_id FROM produto_loja WHERE loja_id = ?", Long.class, lojaId);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'Q', NOW(6), NOW(6))",
                lojaId, categoria);
        long q = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 55.00, 10, '61091000', NOW(6), NOW(6))
                """, q, "Q" + System.nanoTime());
        jdbc.update("""
                INSERT INTO oferta_loja (loja_id, tipo, nome, situacao, desconto_percentual, produto_loja_id, data_criacao, data_atualizacao)
                VALUES (?, 'HORARIO', 'Happy', 'A', 12.50, ?, NOW(6), NOW(6))
                """, lojaId, q);
        String base = "/api/v1/vitrine/" + jdbc.queryForObject("SELECT subdominio FROM loja WHERE id = ?", String.class, lojaId);

        // 55 - 12,5% = 48,13, abaixo dos 50 do outro produto
        mvc.perform(get(base + "/produtos?ordem=MENOR_PRECO")).andExpect(jsonPath("$.conteudo[0].nome").value("Q"))
                .andExpect(jsonPath("$.conteudo[0].precoAPartirDe").value(48.13));
        mvc.perform(get(base + "/produtos?ordem=MAIOR_PRECO")).andExpect(jsonPath("$.conteudo[0].nome").value("P"));
        mvc.perform(get(base + "/produtos?ordem=MAIOR_DESCONTO")).andExpect(jsonPath("$.conteudo[0].nome").value("Q"));
        for (String filtro : new String[] {"precoMaximo=48.13", "promocao=true"}) {
            mvc.perform(get(base + "/produtos?" + filtro)).andExpect(jsonPath("$.totalRegistros").value(1))
                    .andExpect(jsonPath("$.conteudo[0].nome").value("Q"));
        }
        // carrinho com P: sugere Q; com os dois, nada sobra
        mvc.perform(get(base + "/leve-tambem?varianteIds=" + varianteId)).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].nome").value("Q"));
        long varianteQ = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
        mvc.perform(get(base + "/leve-tambem?varianteIds=" + varianteId + "," + varianteQ)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(base + "/facetas")).andExpect(jsonPath("$.precoMinimo").value(48.13))
                .andExpect(jsonPath("$.precoMaximo").value(50.0));
    }

    @Test
    void taxaDoBairroVemDoServidorENaoPodeSerOmitida() throws Exception {
        configurar("50.00");
        String token = carrinhoComDuasUnidades();
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("bairro", "sao  joao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].servico", is("ENTREGA_BAIRRO")))
                .andExpect(jsonPath("$[1].valor", is(7.5)));
        comprar(token, "").andExpect(status().isUnprocessableEntity());
        comprar(token, ",\"servicoFrete\":\"ENTREGA_BAIRRO\",\"bairroEntrega\":\"Outro\"").andExpect(status().isUnprocessableEntity());
        comprar(token, ",\"servicoFrete\":\"ENTREGA_BAIRRO\",\"bairroEntrega\":\"SAO JOAO\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorTotal", is(107.5)))
                .andExpect(jsonPath("$.tempoEstimadoMin", is(25)));
    }

    @Test
    void pagamentoNaEntregaSoQuandoALojaLiga() throws Exception {
        String token = carrinhoComDuasUnidades();
        String dinheiro = "{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"DINHEIRO\",\"trocoPara\":";
        var finalizar = post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON);
        mvc.perform(finalizar.content(dinheiro + "200}")).andExpect(status().isUnprocessableEntity());
        jdbc.update("INSERT INTO loja_config_pagamento (loja_id, na_entrega_ativo, data_criacao, data_atualizacao) VALUES (?, 1, NOW(6), NOW(6))", lojaId);
        mvc.perform(finalizar.content(dinheiro + "90}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(finalizar.content(dinheiro + "200}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao", is("PAGO")))
                .andExpect(jsonPath("$.dataPagamento").value(org.hamcrest.Matchers.nullValue()));
        // sem login: o aparelho só acompanha com o token do carrinho e passa a receber o status
        String push = "/api/v1/vitrine/" + jdbc.queryForObject("SELECT subdominio FROM loja WHERE id = ?", String.class, lojaId) + "/push";
        String resposta = mvc.perform(post(push + "/dispositivos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"t1\",\"plataforma\":\"ANDROID\",\"aceitaMarketing\":false}")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"dispositivoId\":(\\d+)").matcher(resposta);
        assertThat(m.find()).isTrue();
        String caminho = push + "/dispositivos/" + m.group(1) + "/pedidos";
        mvc.perform(post(caminho).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"t1\",\"carrinhoToken\":\"outro\"}")).andExpect(status().isNotFound());
        mvc.perform(post(caminho).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"t1\",\"carrinhoToken\":\"" + token + "\"}")).andExpect(status().isNoContent());
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        new org.springframework.transaction.support.TransactionTemplate(transacoes).executeWithoutResult(s ->
                pushService.etapa(pedidos.findById(pedido).orElseThrow(), br.com.cactusdigital.erp.loja.entity.EtapaDelivery.EM_PREPARO));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM push_notificacao WHERE dispositivo_id = ?", Integer.class,
                Long.parseLong(m.group(1)))).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT estoque_quantidade FROM variante_produto_loja WHERE id = ?", BigDecimal.class, varianteId))
                .isEqualByComparingTo("8");
    }

    @Test
    void pedidoAbaixoDoMinimoERecusado() throws Exception {
        configurar("500.00");
        comprar(carrinhoComDuasUnidades(), ",\"servicoFrete\":\"RETIRADA_NA_LOJA\"").andExpect(status().isUnprocessableEntity());
    }
}
