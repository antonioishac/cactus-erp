package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.dto.FidelidadeDtos;
import br.com.cactusdigital.erp.loja.entity.ClienteLoja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.service.FidelidadeService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.Callable;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Checkout com saldo e código de indicação: concorrência, cancelamento e autoindicação. */
@Testcontainers
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
class FidelidadeCheckoutIntegrationTest {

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
    @Autowired TransactionTemplate tx;
    @Autowired FidelidadeService fidelidade;
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Fd', ?, NOW(6), NOW(6))", "fd" + sufixo);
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
        // cashback 10%, indicação R$ 5 / R$ 3, no máximo 1 indicação paga por pessoa
        fidelidade.salvar(lojaId, new FidelidadeDtos.Programa(true, BigDecimal.ONE, new BigDecimal("0.05"), 10, false, 10,
                BigDecimal.ZERO, BigDecimal.ZERO, true, new BigDecimal("10"), true, new BigDecimal("5"), new BigDecimal("3"),
                BigDecimal.ZERO, 1, 100));
    }

    @Test
    void mesmoSaldoNaoEGastoDuasVezesEmCheckoutsSimultaneos() throws Exception {
        long cliente = cliente("s@x.com", "11911111111");
        creditar(cliente, "20");
        String sessao = sessao(cliente);
        List<Callable<Integer>> tarefas = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            String c = carrinho();
            tarefas.add(() -> finalizar(c, "s@x.com", "11911111111", sessao, ",\"usarSaldo\":true").status());
        }
        assertThat(emParalelo(tarefas)).containsOnly(201);
        assertThat(credito(cliente)).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT SUM(saldo_usado) FROM pedido WHERE loja_id = ?", BigDecimal.class, lojaId))
                .isEqualByComparingTo("20");
    }

    @Test
    void saldoSoParaODonoDaSessaoECancelamentoDevolveUmaVez() throws Exception {
        long cliente = cliente("c@x.com", "11922222222");
        creditar(cliente, "20");
        assertThat(finalizar(carrinho(), "c@x.com", "11922222222", null, ",\"usarSaldo\":true").status()).isEqualTo(422);
        String outra = sessao(cliente("o@x.com", "11933333333"));
        assertThat(finalizar(carrinho(), "c@x.com", "11922222222", outra, ",\"usarSaldo\":true").status()).isEqualTo(422);
        assertThat(credito(cliente)).isEqualByComparingTo("20");

        Resposta r = finalizar(carrinho(), "c@x.com", "11922222222", sessao(cliente), ",\"usarSaldo\":true");
        assertThat(r.status()).isEqualTo(201);
        assertThat(credito(cliente)).isEqualByComparingTo("0");
        assertThat(cancelar(r.id())).isEqualTo(200);
        assertThat(cancelar(r.id())).isEqualTo(409);
        assertThat(credito(cliente)).isEqualByComparingTo("20");
    }

    @Test
    void autoindicacaoEBarradaECodigoPodeSerRepetidoAposCancelamento() throws Exception {
        long dono = cliente("dono@gmail.com", "11944444444");
        codigo(dono, "AMIGO" + lojaId);
        String codigo = ",\"codigoIndicacao\":\"amigo" + lojaId + "\"";
        for (String[] eu : new String[][] {{"dono@gmail.com", "11944444444"}, {"do.no+1@gmail.com", "11955555555"},
                {"laranja@x.com", "(11) 94444-4444"}}) {
            assertThat(finalizar(carrinho(), eu[0], eu[1], null, codigo).status()).as(eu[0]).isEqualTo(422);
        }
        assertThat(finalizar(carrinho(), "semfone@x.com", null, null, codigo).status()).isEqualTo(422);

        Resposta primeiro = finalizar(carrinho(), "novo@x.com", "11966666666", null, codigo);
        assertThat(primeiro.status()).isEqualTo(201);
        assertThat(cancelar(primeiro.id())).isEqualTo(200);
        assertThat(finalizar(carrinho(), "novo@x.com", "11966666666", null, codigo).status()).isEqualTo(201);
        assertThat(finalizar(carrinho(), "novo@x.com", "11966666666", null, codigo).status()).isEqualTo(422);
    }

    @Test
    void limiteDeIndicacoesValeComEntregasSimultaneas() throws Exception {
        long dono = cliente("lim@x.com", "11977777777");
        codigo(dono, "LIM" + lojaId);
        List<Callable<Integer>> entregas = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String email = "ind" + i + "@x.com";
            Resposta r = finalizar(carrinho(), email, "1198888000" + i, null, ",\"codigoIndicacao\":\"LIM" + lojaId + "\"");
            assertThat(r.status()).isEqualTo(201);
            ClienteLoja c = new ClienteLoja(lojaId, "C", email, null, null);
            c.setId(jdbc.queryForObject("SELECT cliente_loja_id FROM pedido WHERE id = ?", Long.class, r.id()));
            Pedido p = Pedido.builder().lojaId(lojaId).clienteLoja(c).valorTotal(new BigDecimal("50")).build();
            p.setId(r.id());
            entregas.add(() -> {
                tx.executeWithoutResult(s -> {
                    jdbc.queryForObject("SELECT COUNT(*) FROM pedido", Integer.class); // fixa a foto da transação
                    fidelidade.pedidoEntregue(p);
                });
                return 0;
            });
        }
        emParalelo(entregas);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM fidelidade_lancamento WHERE cliente_loja_id = ? AND origem = 'INDICACAO'",
                Integer.class, dono)).isEqualTo(1);
    }

    // ---- apoio ----

    private record Resposta(int status, Long id) {}

    private static List<Integer> emParalelo(List<Callable<Integer>> tarefas) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tarefas.size());
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> futuros = new ArrayList<>();
        for (Callable<Integer> t : tarefas) {
            futuros.add(pool.submit(() -> {
                largada.await();
                return t.call();
            }));
        }
        largada.countDown();
        List<Integer> r = new ArrayList<>();
        for (Future<Integer> f : futuros) {
            r.add(f.get());
        }
        pool.shutdown();
        return r;
    }

    private long cliente(String email, String telefone) {
        jdbc.update("INSERT INTO cliente_loja (loja_id, nome, email, telefone, data_criacao, data_atualizacao) "
                + "VALUES (?, 'C', ?, ?, NOW(6), NOW(6))", lojaId, email, telefone);
        return jdbc.queryForObject("SELECT MAX(id) FROM cliente_loja", Long.class);
    }

    private void creditar(long cliente, String valor) {
        jdbc.update("INSERT INTO fidelidade_conta (cliente_loja_id, loja_id, credito) VALUES (?, ?, ?)", cliente, lojaId,
                new BigDecimal(valor));
    }

    private void codigo(long cliente, String codigo) {
        jdbc.update("INSERT INTO fidelidade_conta (cliente_loja_id, loja_id, codigo_indicacao) VALUES (?, ?, ?)", cliente, lojaId, codigo);
    }

    private BigDecimal credito(long cliente) {
        return jdbc.queryForObject("SELECT credito FROM fidelidade_conta WHERE cliente_loja_id = ?", BigDecimal.class, cliente);
    }

    private String sessao(long cliente) throws Exception {
        String token = "sessao-" + cliente;
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        jdbc.update("""
                INSERT INTO acesso_cliente (cliente_loja_id, tipo, token_hash, expira_em, data_criacao, data_atualizacao)
                VALUES (?, 'SESSAO', ?, DATE_ADD(NOW(), INTERVAL 2 DAY), NOW(6), NOW(6))""", cliente, hash);
        return token;
    }

    private String carrinho() throws Exception {
        String c = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(c);
        assertThat(m.find()).isTrue();
        mvc.perform(post("/api/v1/carrinhos/" + m.group(1) + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":1}")).andExpect(status().isCreated());
        return m.group(1);
    }

    private Resposta finalizar(String carrinho, String email, String telefone, String sessao, String extras) throws Exception {
        var req = post("/api/v1/carrinhos/" + carrinho + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"C\",\"email\":\"" + email + "\",\"formaPagamento\":\"PIX\""
                        + (telefone == null ? "" : ",\"telefone\":\"" + telefone + "\"") + extras + "}");
        if (sessao != null) {
            req.header("X-Sessao-Cliente", sessao);
        }
        var resposta = mvc.perform(req).andReturn().getResponse();
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(resposta.getContentAsString());
        return new Resposta(resposta.getStatus(), resposta.getStatus() == 201 && m.find() ? Long.valueOf(m.group(1)) : null);
    }

    private static RequestPostProcessor lojista() {
        return jwt().authorities(new SimpleGrantedAuthority("LOJA_GERENCIAR"), new SimpleGrantedAuthority("LOJA_CONSULTAR"));
    }

    private int cancelar(long pedido) throws Exception {
        return mvc.perform(post("/api/v1/pedidos/" + pedido + "/cancelar").with(lojista())
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"desistiu\"}")).andReturn().getResponse().getStatus();
    }
}
