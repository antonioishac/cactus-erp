package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Cupons com MySQL real: cálculo, regras de validade e limite de usos sob concorrência. */
@Testcontainers
@SpringBootTest
class CupomIntegrationTest {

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
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Cp', ?, NOW(6), NOW(6))", "cp" + sufixo);
        lojaId = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, categoria);
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 50.00, 100, '61091000', NOW(6), NOW(6))
                """, produto, "SKU" + sufixo);
        varianteId = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    private static RequestPostProcessor lojista() {
        return jwt().authorities(new SimpleGrantedAuthority("LOJA_GERENCIAR"), new SimpleGrantedAuthority("LOJA_CONSULTAR"));
    }

    private ResultActions criarCupom(String codigo, String tipo, String valor, String extras) throws Exception {
        return mvc.perform(post("/api/v1/cupons").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + ",\"codigo\":\"" + codigo + "\",\"tipo\":\"" + tipo + "\",\"valor\":" + valor + extras + "}"));
    }

    /** Carrinho com {@code quantidade} unidades de R$ 50,00. */
    private String carrinho(int quantidade) throws Exception {
        String c = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(c);
        assertThat(m.find()).isTrue();
        String token = m.group(1);
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":" + quantidade + "}")).andExpect(status().isCreated());
        return token;
    }

    private ResultActions finalizar(String token, String cupom, String frete) throws Exception {
        String corpo = "{\"nome\":\"C\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\",\"cepEntrega\":\"01310100\""
                + (cupom != null ? ",\"cupom\":\"" + cupom + "\"" : "")
                + (frete != null ? ",\"servicoFrete\":\"" + frete + "\"" : "") + "}";
        return mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    @Test
    void promocaoAutomaticaValeSemCodigoEPerdeParaCupomMaior() throws Exception {
        criarCupom("AUTO10", "PERCENTUAL", "10", ",\"automatico\":true").andExpect(status().isCreated());

        finalizar(carrinho(1), null, null).andExpect(status().isCreated());
        assertThat(ultimoCupom()).isEqualTo("AUTO10");

        criarCupom("MEU50", "PERCENTUAL", "50", "").andExpect(status().isCreated());
        finalizar(carrinho(1), "MEU50", null).andExpect(status().isCreated());
        assertThat(ultimoCupom()).isEqualTo("MEU50");

        criarCupom("MEU05", "PERCENTUAL", "5", "").andExpect(status().isCreated());
        finalizar(carrinho(1), "MEU05", null).andExpect(status().isCreated());
        assertThat(ultimoCupom()).isEqualTo("AUTO10");
        assertThat(jdbc.queryForObject("SELECT usos_realizados FROM cupom_loja WHERE loja_id = ? AND codigo = 'MEU05'",
                Integer.class, lojaId)).isZero();

        String subdominio = jdbc.queryForObject("SELECT subdominio FROM loja WHERE id = ?", String.class, lojaId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/vitrine/" + subdominio + "/promocoes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].valor").value(10.0));
    }

    @Test
    void cupomDeCategoriaSoValeParaItensDaCategoria() throws Exception {
        long categoriaDoItem = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja WHERE loja_id = ?", Long.class, lojaId);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'Outra', NOW(6), NOW(6))", lojaId);
        long outra = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);

        criarCupom("SOOUTRA", "PERCENTUAL", "20", ",\"categoriaLojaId\":" + outra).andExpect(status().isCreated());
        finalizar(carrinho(1), "SOOUTRA", null).andExpect(status().isUnprocessableEntity());

        criarCupom("DACAT", "PERCENTUAL", "20", ",\"categoriaLojaId\":" + categoriaDoItem).andExpect(status().isCreated());
        finalizar(carrinho(2), "DACAT", null).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT valor_desconto FROM pedido WHERE loja_id = ? ORDER BY id DESC LIMIT 1",
                java.math.BigDecimal.class, lojaId)).isEqualByComparingTo("20.00");

        // categoria de outra loja não é aceita
        criarCupom("FORA", "PERCENTUAL", "5", ",\"categoriaLojaId\":99999999").andExpect(status().isNotFound());
    }

    @Test
    void cupomDeProdutoSoValeParaOProduto() throws Exception {
        long doItem = jdbc.queryForObject("SELECT produto_loja_id FROM variante_produto_loja WHERE id = ?", Long.class, varianteId);
        long categoria = jdbc.queryForObject("SELECT categoria_loja_id FROM produto_loja WHERE id = ?", Long.class, doItem);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'Outro', NOW(6), NOW(6))",
                lojaId, categoria);
        long outro = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);

        criarCupom("PROUTRO", "PERCENTUAL", "10", ",\"produtoLojaId\":" + outro).andExpect(status().isCreated());
        finalizar(carrinho(1), "PROUTRO", null).andExpect(status().isUnprocessableEntity());

        criarCupom("PRITEM", "VALOR_FIXO", "7.50", ",\"produtoLojaId\":" + doItem + ",\"automatico\":true").andExpect(status().isCreated());
        String sub = jdbc.queryForObject("SELECT subdominio FROM loja WHERE id = ?", String.class, lojaId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/vitrine/" + sub + "/promocoes"))
                .andExpect(jsonPath("$[0].escopoNome").value("P"));
        finalizar(carrinho(2), "PRITEM", null).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT valor_desconto FROM pedido WHERE loja_id = ? ORDER BY id DESC LIMIT 1",
                java.math.BigDecimal.class, lojaId)).isEqualByComparingTo("7.50");

        criarCupom("PRFORA", "PERCENTUAL", "5", ",\"produtoLojaId\":99999999").andExpect(status().isNotFound());
    }

    @Test
    void precoPorHorarioEComboSaemDoServidorESomemQuandoDesativados() throws Exception {
        String token = carrinho(3);
        String horario = oferta("\"tipo\":\"HORARIO\",\"nome\":\"Happy\",\"descontoPercentual\":20");
        oferta("\"tipo\":\"COMBO\",\"nome\":\"Dupla\",\"precoCombo\":70,\"itens\":[{\"varianteId\":" + varianteId + ",\"quantidade\":2}]");
        String sub = jdbc.queryForObject("SELECT subdominio FROM loja WHERE id = ?", String.class, lojaId);
        var get = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/vitrine/" + sub + "/ofertas");
        mvc.perform(get).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        // Carrinho aberto antes da oferta: 3 x 40; uma dupla (80) sai por 70.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/carrinhos/" + token))
                .andExpect(jsonPath("$.valorTotal", is(120.0)))
                .andExpect(jsonPath("$.descontoCombos", is(10.0)))
                .andExpect(jsonPath("$.combos[0]", is("Dupla")));
        finalizar(token, null, null).andExpect(status().isCreated()).andExpect(jsonPath("$.valorTotal", is(110.0)));

        String depois = carrinho(1);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch("/api/v1/ofertas/" + horario + "/situacao").param("situacao", "INATIVO").with(lojista()))
                .andExpect(status().isOk());
        finalizar(depois, null, null).andExpect(status().isCreated()).andExpect(jsonPath("$.valorTotal", is(50.0)));
    }

    @Test
    void levePagueAbateNoCarrinhoEVaiAoCaixaPeloProdutoDoErp() throws Exception {
        jdbc.update("UPDATE variante_produto_loja SET produto_erp_id = 777 WHERE id = ?", varianteId);
        oferta("\"tipo\":\"LEVE_PAGUE\",\"nome\":\"3 por 2\",\"pagueQuantidade\":2,\"itens\":[{\"varianteId\":" + varianteId
                + ",\"quantidade\":3}]");
        // 7 x 50: dois grupos de 3, um grátis em cada.
        finalizar(carrinho(7), null, null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorDesconto", is(100.0)));

        Long empresaId = 9001L;
        jdbc.update("UPDATE loja SET empresa_id = ? WHERE id = ?", empresaId, lojaId);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/pdv-ofertas")
                        .param("empresaId", empresaId.toString())
                        .with(jwt().authorities(new SimpleGrantedAuthority("LOJA_PDV_OPERAR"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nome == '3 por 2')].itens[0].produtoErpId").value(777));
    }

    private String oferta(String campos) throws Exception {
        String corpo = mvc.perform(post("/api/v1/ofertas").with(lojista()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "," + campos + "}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(corpo);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    private String ultimoCupom() {
        return jdbc.queryForObject("SELECT cupom_codigo FROM pedido WHERE loja_id = ? ORDER BY id DESC LIMIT 1",
                String.class, lojaId);
    }

    @Test
    void cupomPercentualDescontaSoOSubtotalEMaiusculasNaoImportam() throws Exception {
        criarCupom("dez", "PERCENTUAL", "10", "").andExpect(status().isCreated()).andExpect(jsonPath("$.codigo", is("DEZ")));
        // 2 × 50 = 100; 10% = 10; frete EXPRESSO (0,6 kg): 28,60 não sofre desconto → 100 − 10 + 28,60 = 118,60.
        finalizar(carrinho(2), "Dez", "EXPRESSO").andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorSubtotal", is(100.0)))
                .andExpect(jsonPath("$.valorDesconto", is(10.0)))
                .andExpect(jsonPath("$.cupomCodigo", is("DEZ")))
                .andExpect(jsonPath("$.valorFrete", is(28.6)))
                .andExpect(jsonPath("$.valorTotal", is(118.6)));
    }

    @Test
    void cupomDeValorFixoMaiorQueOSubtotalZeraOSubtotalMasNaoNegativa() throws Exception {
        criarCupom("GRANDE", "VALOR_FIXO", "500.00", "").andExpect(status().isCreated());
        finalizar(carrinho(1), "GRANDE", null).andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorDesconto", is(50.0)))
                .andExpect(jsonPath("$.valorTotal", is(0.0)));
    }

    @Test
    void cupomInvalidoRetorna422SemFinalizarOCarrinho() throws Exception {
        criarCupom("VENCIDO", "VALOR_FIXO", "5", ",\"validoAte\":\"2020-01-01\"").andExpect(status().isCreated());
        criarCupom("MINIMO", "VALOR_FIXO", "5", ",\"valorMinimo\":200").andExpect(status().isCreated());
        String inativo = criarCupom("INATIVO", "VALOR_FIXO", "5", "").andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(inativo);
        assertThat(m.find()).isTrue();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .patch("/api/v1/cupons/" + m.group(1) + "/situacao").param("situacao", "INATIVO").with(lojista()))
                .andExpect(status().isOk());

        String token = carrinho(1);
        String[][] casos = {{"VENCIDO", "venceu em 01/01/2020"}, {"MINIMO", "Faltam R$ 150,00"},
                {"INATIVO", "inativo"}, {"NAOEXISTE", "não encontrado"}};
        for (String[] c : casos) {
            finalizar(token, c[0], null).andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.detail", org.hamcrest.Matchers.containsString(c[1])));
        }
        finalizar(token, null, null).andExpect(status().isCreated()).andExpect(jsonPath("$.valorTotal", is(50.0)));
    }

    @Test
    void codigoDuplicadoRetorna409PercentualAcimaDeCemRetorna422ESemAuthorityRetorna403() throws Exception {
        criarCupom("UNICO", "VALOR_FIXO", "5", "").andExpect(status().isCreated());
        criarCupom("unico", "VALOR_FIXO", "5", "").andExpect(status().isConflict());
        criarCupom("DEMAIS", "PERCENTUAL", "101", "").andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/cupons").with(jwt()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + ",\"codigo\":\"X\",\"tipo\":\"VALOR_FIXO\",\"valor\":1}")).andExpect(status().isForbidden());
    }

    @Test
    void cupomDeUsoUnicoUsadoPorCheckoutsSimultaneosGeraUmSoPedidoComDesconto() throws Exception {
        criarCupom("UMA", "VALOR_FIXO", "10", ",\"usosMaximos\":1").andExpect(status().isCreated());
        int threads = 5;
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tokens.add(carrinho(1));
        }
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (String token : tokens) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return finalizar(token, "UMA", null).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        int aceitos = 0;
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            if (codigo == 201) {
                aceitos++;
            } else {
                assertThat(codigo).as("rejeitado com erro de negócio, nunca 500").isEqualTo(422);
            }
        }
        pool.shutdown();
        assertThat(aceitos).as("pedidos que usaram o cupom").isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT usos_realizados FROM cupom_loja WHERE loja_id = ? AND codigo = 'UMA'", Integer.class, lojaId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pedido WHERE loja_id = ? AND cupom_codigo = 'UMA'", Integer.class, lojaId))
                .isEqualTo(1);
    }

    @Test
    void cancelarPedidoComCupomDevolveOUsoEPermiteUsarDeNovo() throws Exception {
        criarCupom("VOLTA", "VALOR_FIXO", "10", ",\"usosMaximos\":1").andExpect(status().isCreated());
        String corpo = finalizar(carrinho(1), "VOLTA", null).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(corpo);
        assertThat(m.find()).isTrue();
        finalizar(carrinho(1), "VOLTA", null).andExpect(status().isUnprocessableEntity());

        mvc.perform(post("/api/v1/pedidos/" + m.group(1) + "/cancelar").with(lojista())
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"desistiu\"}")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT usos_realizados FROM cupom_loja WHERE loja_id = ? AND codigo = 'VOLTA'", Integer.class, lojaId)).isZero();
        finalizar(carrinho(1), "VOLTA", null).andExpect(status().isCreated()).andExpect(jsonPath("$.valorDesconto", is(10.0)));
    }
}
