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

/** Frete no carrinho/checkout com MySQL real: cotação pública, preço sempre recalculado no servidor. */
@Testcontainers
@SpringBootTest
class FreteIntegrationTest {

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

    @Test
    void cotacaoEPublicaEIncluiRetiradaMaisOpcoesDoProvedor() throws Exception {
        String token = carrinhoComDuasUnidades();
        // 2 × 0,300 kg = 0,6 kg; CEP 01310100 (região 0): ECONOMICO 15 + 4×0,6 = 17,40; EXPRESSO 25 + 6×0,6 = 28,60.
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "01310-100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)))
                .andExpect(jsonPath("$[0].servico", is("RETIRADA_NA_LOJA")))
                .andExpect(jsonPath("$[0].valor", is(0.0)))
                .andExpect(jsonPath("$[1].servico", is("ECONOMICO")))
                .andExpect(jsonPath("$[1].valor", is(17.4)))
                .andExpect(jsonPath("$[2].servico", is("PADRAO")))
                .andExpect(jsonPath("$[2].valor", is(23.0)))
                .andExpect(jsonPath("$[3].servico", is("EXPRESSO")))
                .andExpect(jsonPath("$[3].valor", is(28.6)))
                .andExpect(jsonPath("$[3].prazoDias", is(3)));
    }

    @Test
    void cotacaoParaOutraRegiaoSobePrecoEPrazo() throws Exception {
        String token = carrinhoComDuasUnidades();
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "69900000"))
                .andExpect(jsonPath("$[1].valor", is(20.88)))
                .andExpect(jsonPath("$[1].prazoDias", is(10)));
    }

    @Test
    void cepInvalidoRetorna422() throws Exception {
        String token = carrinhoComDuasUnidades();
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "123")).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void checkoutComServicoGravaFreteNoPedidoEAjustaTotalEPagamento() throws Exception {
        String token = carrinhoComDuasUnidades();
        finalizar(token, "01310100", "EXPRESSO").andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorSubtotal", is(100.0)))
                .andExpect(jsonPath("$.valorFrete", is(28.6)))
                .andExpect(jsonPath("$.valorTotal", is(128.6)))
                .andExpect(jsonPath("$.servicoFrete", is("EXPRESSO")))
                .andExpect(jsonPath("$.prazoFreteDias", is(3)));

        mvc.perform(post("/api/v1/carrinhos/" + token + "/pagamento")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.valor", is(128.6)));
        BigDecimal total = jdbc.queryForObject("SELECT valor_total FROM pedido ORDER BY id DESC LIMIT 1", BigDecimal.class);
        assertThat(total).isEqualByComparingTo("128.60");
    }

    @Test
    void retiradaNaLojaNaoCobraFreteNemExigeCep() throws Exception {
        String token = carrinhoComDuasUnidades();
        finalizar(token, null, "RETIRADA_NA_LOJA").andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorFrete", is(0.0)))
                .andExpect(jsonPath("$.valorTotal", is(100.0)));
    }

    @Test
    void servicoInexistenteOuSemCepRetorna422ENaoFinalizaOCarrinho() throws Exception {
        String token = carrinhoComDuasUnidades();
        finalizar(token, "01310100", "TELEPORTE").andExpect(status().isUnprocessableEntity());
        finalizar(token, null, "EXPRESSO").andExpect(status().isUnprocessableEntity());
        // Carrinho continua aberto: um checkout correto ainda funciona.
        finalizar(token, "01310100", "ECONOMICO").andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorTotal", is(117.4)));
    }

    @Test
    void checkoutSemServicoMantemOComportamentoAnteriorSemFrete() throws Exception {
        String token = carrinhoComDuasUnidades();
        finalizar(token, null, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorTotal", is(100.0)));
    }

    @Test
    void freteGratisAcimaDoLimiteZeraOsServicosDoProvedorMasNaoAbaixo() throws Exception {
        jdbc.update("UPDATE loja SET frete_gratis_acima = 100.00 WHERE id = ?", lojaId);

        String token = carrinhoComDuasUnidades(); // subtotal 100,00 — atinge o limite
        mvc.perform(get("/api/v1/carrinhos/" + token + "/frete").param("cep", "01310100"))
                .andExpect(jsonPath("$[1].valor", is(0.0)))
                .andExpect(jsonPath("$[1].nome", is("Econômico (frete grátis)")))
                .andExpect(jsonPath("$[2].valor", is(0.0)));
        finalizar(token, "01310100", "EXPRESSO").andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorFrete", is(0.0)))
                .andExpect(jsonPath("$.valorTotal", is(100.0)));

        // 1 unidade = 50,00, abaixo do limite: frete normal (15 + 4 × 0,3 = 16,20).
        String curto = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(curto);
        assertThat(m.find()).isTrue();
        mvc.perform(post("/api/v1/carrinhos/" + m.group(1) + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":1}")).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/carrinhos/" + m.group(1) + "/frete").param("cep", "01310100"))
                .andExpect(jsonPath("$[1].valor", is(16.2)));
    }
}
