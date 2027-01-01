package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
@SpringBootTest(properties = "spring.rabbitmq.listener.simple.auto-startup=false")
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

    private org.springframework.test.web.servlet.ResultActions codigo(String para, String codigo) throws Exception {
        return mvc.perform(post("/api/v1/vitrine/{s}/acesso/codigo", sub).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"codigo\":\"%s\"}".formatted(para, codigo)));
    }

    private String codigoEnviado() {
        var m = Pattern.compile("código (\\d{6})")
                .matcher(jdbc.queryForObject("SELECT corpo FROM notificacao_loja ORDER BY id DESC LIMIT 1", String.class));
        assertThat(m.find()).isTrue();
        return m.group(1);
    }

    @Test
    void codigoEntraUmaVezEPedidoMostraEntregador() throws Exception {
        long loja = jdbc.queryForObject("SELECT loja_id FROM pedido ORDER BY id DESC LIMIT 1", Long.class);
        jdbc.update("INSERT INTO entregador (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'João', NOW(6), NOW(6))", loja);
        jdbc.update("UPDATE pedido SET entregador_id = (SELECT MAX(id) FROM entregador) WHERE loja_id = ?", loja);
        pedir(sub, email);
        String certo = codigoEnviado();
        String corpo = codigo(email, certo).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        codigo(email, certo).andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub)
                        .header("X-Sessao-Cliente", corpo.replaceAll(".*\"sessao\":\"([^\"]+)\".*", "$1")))
                .andExpect(jsonPath("$.conteudo[0].entregador", is("João")));
    }

    @Test
    void codigoEsgotaEmCincoErrosExpiraENaoRevelaConta() throws Exception {
        pedir(sub, email);
        String certo = codigoEnviado();
        String errado = certo.equals("000000") ? "000001" : "000000";
        codigo("ninguem@x.com", certo).andExpect(status().isUnprocessableContent());
        for (int i = 0; i < 5; i++) {
            codigo(email, errado).andExpect(status().isUnprocessableContent());
        }
        codigo(email, certo).andExpect(status().isUnprocessableContent());

        pedir(sub, email);
        jdbc.update("UPDATE acesso_cliente SET expira_em = expira_em - INTERVAL 11 MINUTE");
        codigo(email, codigoEnviado()).andExpect(status().isUnprocessableContent());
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

    private org.springframework.test.web.servlet.ResultActions devolver(String sessao, long pedido) throws Exception {
        return mvc.perform(post("/api/v1/vitrine/{s}/meus-pedidos/{p}/devolucao", sub, pedido)
                .header("X-Sessao-Cliente", sessao).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Não serviu\"}"));
    }

    private org.springframework.test.web.servlet.ResultActions loja(String acao, long devolucao, String corpo, long lojaDoToken)
            throws Exception {
        var lojista = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(j -> j.claim("lojaId", lojaDoToken))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("LOJA_GERENCIAR"));
        return mvc.perform(post("/api/v1/devolucoes/{d}/{a}", devolucao, acao).with(lojista)
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    @Test
    void devolucaoDoPedidoAteOEstoqueVoltar() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long lojaId = jdbc.queryForObject("SELECT loja_id FROM pedido WHERE id = ?", Long.class, pedido);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class));
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 10, 4, '61091000', NOW(6), NOW(6))
                """, jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class), sub);
        long variante = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO item_pedido (pedido_id, variante_produto_loja_id, sku_snapshot, nome_snapshot, quantidade, preco_unitario,
                                         valor_total, data_criacao, data_atualizacao)
                VALUES (?, ?, 'S', 'Camiseta', 1, 10, 10, NOW(6), NOW(6))
                """, pedido, variante);
        String sessao = entrar();

        devolver(sessao, pedido + 1000).andExpect(status().isNotFound());
        devolver(sessao, pedido).andExpect(status().isAccepted());
        devolver(sessao, pedido).andExpect(status().isUnprocessableContent());
        long devolucao = jdbc.queryForObject("SELECT MAX(id) FROM devolucao", Long.class);

        loja("concluir", devolucao, "{\"reporEstoque\":true}", lojaId).andExpect(status().isConflict());
        loja("aprovar", devolucao, "{}", lojaId + 1000).andExpect(status().isForbidden());
        loja("recusar", devolucao, "{}", lojaId).andExpect(status().isUnprocessableContent());
        loja("aprovar", devolucao, "{\"resposta\":\"Envie de volta\"}", lojaId).andExpect(status().isOk());
        loja("concluir", devolucao, "{\"reporEstoque\":true}", lojaId)
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao", is("CONCLUIDA")));
        loja("concluir", devolucao, "{\"reporEstoque\":true}", lojaId).andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT estoque_quantidade FROM variante_produto_loja WHERE id = ?",
                java.math.BigDecimal.class, variante)).isEqualByComparingTo("5");
        assertThat(jdbc.queryForObject("SELECT situacao FROM pedido WHERE id = ?", String.class, pedido)).isEqualTo("DEVOLVIDO");
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(jsonPath("$.conteudo[0].devolucao", is("CONCLUIDA")))
                .andExpect(jsonPath("$.conteudo[0].podeDevolver", is(false)));
    }

    @Test
    void devolucaoParcialReembolsaSoOQueVoltouComOCupomRateado() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long lojaId = jdbc.queryForObject("SELECT loja_id FROM pedido WHERE id = ?", Long.class, pedido);
        jdbc.update("UPDATE pedido SET valor_subtotal = 40, valor_desconto = 4, valor_frete = 5, valor_total = 41, data_pagamento = NOW(6) WHERE id = ?", pedido);
        long camisetas = item(pedido, lojaId, "Camiseta", 3, 10, "a" + sub);
        item(pedido, lojaId, "Meia", 1, 10, "b" + sub);
        jdbc.update("""
                INSERT INTO pagamento_pedido (pedido_id, gateway, referencia_externa, forma_pagamento, valor, situacao,
                                              data_criacao, data_atualizacao)
                VALUES (?, 'SIMULADOR', ?, 'PIX', 41, 'APROVADO', NOW(6), NOW(6))
                """, pedido, "SIM-" + sub);
        jdbc.update("""
                INSERT INTO integracao_financeira (loja_id, pedido_id, tipo, empresa_id, cliente_erp_id, valor, data_emissao,
                                                   data_vencimento, situacao, tentativas, data_criacao, data_atualizacao)
                VALUES (?, ?, 'LANCAR', 1, 1, 41, CURDATE(), CURDATE(), 'ENVIADO', 1, NOW(6), NOW(6))
                """, lojaId, pedido);
        String sessao = entrar();

        devolverItens(sessao, pedido, camisetas, "4").andExpect(status().isUnprocessableContent());
        devolverItens(sessao, pedido, camisetas + 1000, "1").andExpect(status().isUnprocessableContent());
        devolverItens(sessao, pedido, camisetas, "2").andExpect(status().isAccepted());
        long devolucao = jdbc.queryForObject("SELECT MAX(id) FROM devolucao", Long.class);

        loja("aprovar", devolucao, "{}", lojaId).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorDevolucao", is(18.00)))
                .andExpect(jsonPath("$.itens", hasSize(1)));
        loja("concluir", devolucao, "{\"reporEstoque\":true}", lojaId).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorReembolsado", is(18.00)));

        assertThat(jdbc.queryForObject("SELECT estoque_quantidade FROM variante_produto_loja WHERE sku = ?",
                java.math.BigDecimal.class, "a" + sub)).isEqualByComparingTo("6");
        assertThat(jdbc.queryForObject("SELECT estoque_quantidade FROM variante_produto_loja WHERE sku = ?",
                java.math.BigDecimal.class, "b" + sub)).isEqualByComparingTo("4");
        assertThat(jdbc.queryForObject("SELECT situacao FROM pedido WHERE id = ?", String.class, pedido)).isEqualTo("ENVIADO");
        assertThat(jdbc.queryForObject("SELECT situacao FROM pagamento_pedido WHERE pedido_id = ?", String.class, pedido))
                .isEqualTo("APROVADO");
        assertThat(jdbc.queryForObject("SELECT valor FROM integracao_financeira WHERE pedido_id = ? AND tipo = 'REDUZIR'",
                java.math.BigDecimal.class, pedido)).isEqualByComparingTo("23");
        var lojista = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(j -> j.claim("lojaId", lojaId))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("LOJA_CONSULTAR"));
        mvc.perform(get("/api/v1/lojas/{id}/analytics", lojaId).with(lojista))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.faturamento", is(23.00)))
                // o ranking também desconta as 2 camisetas que voltaram
                .andExpect(jsonPath("$.maisVendidos", hasSize(2)))
                .andExpect(jsonPath("$.maisVendidos[*].quantidade", org.hamcrest.Matchers.everyItem(is(1.000000))))
                .andExpect(jsonPath("$.maisVendidos[*].valor", org.hamcrest.Matchers.everyItem(is(10.00))));
    }

    @Test
    void devolucaoParcialComValeTrocaGeraCupomEmVezDeEstornar() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long lojaId = jdbc.queryForObject("SELECT loja_id FROM pedido WHERE id = ?", Long.class, pedido);
        jdbc.update("UPDATE pedido SET valor_subtotal = 40, valor_desconto = 4, valor_frete = 5, valor_total = 41, data_pagamento = NOW(6) WHERE id = ?", pedido);
        long camisetas = item(pedido, lojaId, "Camiseta", 3, 10, "v" + sub);
        item(pedido, lojaId, "Meia", 1, 10, "w" + sub);
        jdbc.update("""
                INSERT INTO pagamento_pedido (pedido_id, gateway, referencia_externa, forma_pagamento, valor, situacao,
                                              data_criacao, data_atualizacao)
                VALUES (?, 'SIMULADOR', ?, 'PIX', 41, 'APROVADO', NOW(6), NOW(6))
                """, pedido, "SIMV-" + sub);
        String sessao = entrar();

        devolverItens(sessao, pedido, camisetas, "2").andExpect(status().isAccepted());
        long devolucao = jdbc.queryForObject("SELECT MAX(id) FROM devolucao", Long.class);
        loja("aprovar", devolucao, "{}", lojaId).andExpect(status().isOk());
        loja("concluir", devolucao, "{\"reporEstoque\":true,\"formaReembolso\":\"VALE_TROCA\"}", lojaId).andExpect(status().isOk())
                .andExpect(jsonPath("$.valorReembolsado", is(18.00)))
                .andExpect(jsonPath("$.formaReembolso", is("VALE_TROCA")))
                .andExpect(jsonPath("$.codigoVale", org.hamcrest.Matchers.startsWith("VALE-")));

        String codigo = jdbc.queryForObject("SELECT codigo_vale FROM devolucao WHERE id = ?", String.class, devolucao);
        assertThat(jdbc.queryForObject("SELECT valor FROM cupom_loja WHERE loja_id = ? AND codigo = ?", java.math.BigDecimal.class, lojaId, codigo))
                .isEqualByComparingTo("18");
        assertThat(jdbc.queryForObject("SELECT usos_maximos FROM cupom_loja WHERE loja_id = ? AND codigo = ?", Integer.class, lojaId, codigo)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT tipo FROM cupom_loja WHERE loja_id = ? AND codigo = ?", String.class, lojaId, codigo)).isEqualTo("VALOR_FIXO");
        // o gateway não foi chamado: o pagamento continua aprovado e o aviso ao comprador traz o código
        assertThat(jdbc.queryForObject("SELECT situacao FROM pagamento_pedido WHERE pedido_id = ?", String.class, pedido)).isEqualTo("APROVADO");
        assertThat(jdbc.queryForObject("SELECT corpo FROM notificacao_loja WHERE pedido_id = ? AND evento = 'DEVOLUCAO_CONCLUIDA'", String.class, pedido))
                .contains(codigo);
        // o comprador também vê o código na própria conta
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(jsonPath("$.conteudo[0].codigoVale", is(codigo)));
    }

    @Test
    void trocaReservaAVarianteNovaEDaSaidaDelaAoReceberAOriginal() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long lojaId = jdbc.queryForObject("SELECT loja_id FROM pedido WHERE id = ?", Long.class, pedido);
        jdbc.update("UPDATE pedido SET valor_subtotal = 10, valor_total = 10, data_pagamento = NOW(6) WHERE id = ?", pedido);
        long camiseta = item(pedido, lojaId, "Camiseta", 1, 10, "p" + sub);
        long original = jdbc.queryForObject("SELECT variante_produto_loja_id FROM item_pedido WHERE id = ?", Long.class, camiseta);
        long maior = variante(original, "g" + sub, 10);
        long maisCara = variante(original, "x" + sub, 12);
        String sessao = entrar();
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(jsonPath("$.conteudo[0].itens[0].trocas", hasSize(1)))
                .andExpect(jsonPath("$.conteudo[0].itens[0].trocas[0].descricao", is("g" + sub)));

        trocar(sessao, pedido, camiseta, maisCara).andExpect(status().isUnprocessableContent());
        trocar(sessao, pedido, camiseta, original).andExpect(status().isUnprocessableContent());
        trocar(sessao, pedido, camiseta, maior).andExpect(status().isAccepted());
        long devolucao = jdbc.queryForObject("SELECT MAX(id) FROM devolucao", Long.class);

        loja("aprovar", devolucao, "{}", lojaId).andExpect(status().isOk())
                .andExpect(jsonPath("$.formaReembolso", is("TROCA")))
                .andExpect(jsonPath("$.itens[0].trocaPor", is("g" + sub)));
        assertThat(estoque(maior, "estoque_reservado")).isEqualByComparingTo("1");

        loja("concluir", devolucao, "{\"reporEstoque\":true,\"codigoRastreioTroca\":\"BR123\"}", lojaId)
                .andExpect(status().isOk()).andExpect(jsonPath("$.valorReembolsado", is(0)));
        assertThat(estoque(maior, "estoque_reservado")).isEqualByComparingTo("0");
        assertThat(estoque(maior, "estoque_quantidade")).isEqualByComparingTo("3");
        assertThat(estoque(original, "estoque_quantidade")).isEqualByComparingTo("5");
        assertThat(jdbc.queryForObject("SELECT situacao FROM pedido WHERE id = ?", String.class, pedido)).isEqualTo("ENVIADO");
        mvc.perform(get("/api/v1/vitrine/{s}/meus-pedidos", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(jsonPath("$.conteudo[0].codigoRastreioTroca", is("BR123")));
    }

    @Test
    void trocaRecusadaOuPagaEmValeSoltaAReserva() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long lojaId = jdbc.queryForObject("SELECT loja_id FROM pedido WHERE id = ?", Long.class, pedido);
        jdbc.update("UPDATE pedido SET valor_subtotal = 10, valor_total = 10 WHERE id = ?", pedido);
        long camiseta = item(pedido, lojaId, "Camiseta", 1, 10, "r" + sub);
        long original = jdbc.queryForObject("SELECT variante_produto_loja_id FROM item_pedido WHERE id = ?", Long.class, camiseta);
        long maior = variante(original, "s" + sub, 10);
        String sessao = entrar();
        trocar(sessao, pedido, camiseta, maior).andExpect(status().isAccepted());
        long devolucao = jdbc.queryForObject("SELECT MAX(id) FROM devolucao", Long.class);
        loja("aprovar", devolucao, "{}", lojaId).andExpect(status().isOk());

        loja("recusar", devolucao, "{\"resposta\":\"Não chegou\"}", lojaId).andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao", is("RECUSADA")));
        assertThat(estoque(maior, "estoque_reservado")).isEqualByComparingTo("0");

        jdbc.update("UPDATE devolucao SET situacao = 'SOLICITADA' WHERE id = ?", devolucao);
        loja("aprovar", devolucao, "{}", lojaId).andExpect(status().isOk());
        loja("concluir", devolucao, "{\"reporEstoque\":true,\"formaReembolso\":\"VALE_TROCA\"}", lojaId)
                .andExpect(status().isOk());
        assertThat(estoque(maior, "estoque_reservado")).isEqualByComparingTo("0");
        assertThat(estoque(maior, "estoque_quantidade")).isEqualByComparingTo("4");
        assertThat(jdbc.queryForObject("SELECT situacao FROM pedido WHERE id = ?", String.class, pedido)).isEqualTo("DEVOLVIDO");
    }

    private long variante(long original, String sku, int preco) {
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                SELECT produto_loja_id, ?, ?, 4, '61091000', NOW(6), NOW(6) FROM variante_produto_loja WHERE id = ?
                """, sku, preco, original);
        return jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    private java.math.BigDecimal estoque(long variante, String coluna) {
        return jdbc.queryForObject("SELECT " + coluna + " FROM variante_produto_loja WHERE id = ?", java.math.BigDecimal.class, variante);
    }

    private org.springframework.test.web.servlet.ResultActions trocar(String sessao, long pedido, long item, long variante)
            throws Exception {
        return mvc.perform(post("/api/v1/vitrine/{s}/meus-pedidos/{p}/devolucao", sub, pedido)
                .header("X-Sessao-Cliente", sessao).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"Tamanho\",\"itens\":[{\"itemPedidoId\":" + item + ",\"quantidade\":1,\"varianteTrocaId\":"
                        + variante + "}]}"));
    }

    @Test
    void comAprovacaoPreviaAAvaliacaoSoApareceDepoisDeLiberada() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long lojaId = jdbc.queryForObject("SELECT loja_id FROM pedido WHERE id = ?", Long.class, pedido);
        jdbc.update("UPDATE pedido SET situacao = 'ENTREGUE' WHERE id = ?", pedido);
        item(pedido, lojaId, "Boné", 1, 10, "m" + sub);
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("INSERT INTO loja_configuracao (loja_id, avaliacao_exige_aprovacao, data_criacao, data_atualizacao) "
                + "VALUES (?, TRUE, NOW(6), NOW(6))", lojaId);
        String sessao = entrar();

        mvc.perform(post("/api/v1/vitrine/{s}/meus-pedidos/{p}/avaliacoes", sub, pedido).header("X-Sessao-Cliente", sessao)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"produtoId\":" + produto + ",\"nota\":5}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/vitrine/{s}/produtos/{p}/avaliacoes", sub, produto))
                .andExpect(jsonPath("$.conteudo", hasSize(0)));
        assertThat(jdbc.queryForObject("SELECT aguardando_aprovacao FROM avaliacao_produto WHERE pedido_id = ?",
                Boolean.class, pedido)).isTrue();

        var staff = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(j -> j.claim("lojaId", lojaId))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("LOJA_GERENCIAR"));
        long avaliacao = jdbc.queryForObject("SELECT MAX(id) FROM avaliacao_produto", Long.class);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/avaliacoes/{a}", avaliacao)
                        .with(staff).contentType(MediaType.APPLICATION_JSON).content("{\"oculta\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.aguardandoAprovacao", is(false)));
        mvc.perform(get("/api/v1/vitrine/{s}/produtos/{p}/avaliacoes", sub, produto))
                .andExpect(jsonPath("$.conteudo", hasSize(1)));
    }

    private long item(long pedido, long lojaId, String nome, int quantidade, int preco, String sku) {
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, NOW(6), NOW(6))", lojaId, nome);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, ?, NOW(6), NOW(6))",
                lojaId, jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class), nome);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, ?, 4, '61091000', NOW(6), NOW(6))
                """, jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class), sku, preco);
        jdbc.update("""
                INSERT INTO item_pedido (pedido_id, variante_produto_loja_id, sku_snapshot, nome_snapshot, quantidade, preco_unitario,
                                         valor_total, data_criacao, data_atualizacao)
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW(6), NOW(6))
                """, pedido, jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class), sku, nome,
                quantidade, preco, quantidade * preco);
        return jdbc.queryForObject("SELECT MAX(id) FROM item_pedido", Long.class);
    }

    private org.springframework.test.web.servlet.ResultActions devolverItens(String sessao, long pedido, long item, String quantidade)
            throws Exception {
        return mvc.perform(post("/api/v1/vitrine/{s}/meus-pedidos/{p}/devolucao", sub, pedido)
                .header("X-Sessao-Cliente", sessao).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"Não serviu\",\"itens\":[{\"itemPedidoId\":%d,\"quantidade\":%s}]}".formatted(item, quantidade)));
    }

    @Test
    void soAvaliaQuemRecebeuEUmaVez() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long lojaId = jdbc.queryForObject("SELECT loja_id FROM pedido WHERE id = ?", Long.class, pedido);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class));
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 10, 4, '61091000', NOW(6), NOW(6))
                """, produto, "av" + sub);
        jdbc.update("""
                INSERT INTO item_pedido (pedido_id, variante_produto_loja_id, sku_snapshot, nome_snapshot, quantidade, preco_unitario,
                                         valor_total, data_criacao, data_atualizacao)
                VALUES (?, ?, 'S', 'Camiseta', 1, 10, 10, NOW(6), NOW(6))
                """, pedido, jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class));
        String sessao = entrar();
        String corpo = "{\"produtoId\":" + produto + ",\"nota\":4,\"comentario\":\"Boa\"}";
        var avaliar = post("/api/v1/vitrine/{s}/meus-pedidos/{p}/avaliacoes", sub, pedido)
                .header("X-Sessao-Cliente", sessao).contentType(MediaType.APPLICATION_JSON).content(corpo);

        mvc.perform(avaliar).andExpect(status().isUnprocessableContent()); // ainda não entregue
        jdbc.update("UPDATE pedido SET situacao = 'ENTREGUE' WHERE id = ?", pedido);
        mvc.perform(avaliar).andExpect(status().isCreated());
        mvc.perform(avaliar).andExpect(status().isUnprocessableContent());

        mvc.perform(get("/api/v1/vitrine/{s}/produtos/{p}", sub, produto))
                .andExpect(jsonPath("$.notaMedia", is(4.0))).andExpect(jsonPath("$.totalAvaliacoes", is(1)));
        mvc.perform(get("/api/v1/vitrine/{s}/produtos/{p}/avaliacoes", sub, produto))
                .andExpect(jsonPath("$.conteudo[0].comentario", is("Boa")));

        long avaliacao = jdbc.queryForObject("SELECT MAX(id) FROM avaliacao_produto", Long.class);
        var moderar = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/avaliacoes/{a}", avaliacao)
                .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                        .jwt(j -> j.claim("lojaId", lojaId))
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("LOJA_GERENCIAR")))
                .contentType(MediaType.APPLICATION_JSON).content("{\"oculta\":true}");
        mvc.perform(moderar).andExpect(status().isOk());
        mvc.perform(get("/api/v1/vitrine/{s}/produtos/{p}", sub, produto)).andExpect(jsonPath("$.totalAvaliacoes", is(0)));
    }

    @Test
    void foraDoPrazoDeEntregaNaoDevolve() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        jdbc.update("UPDATE pedido SET situacao = 'ENTREGUE', data_entrega = NOW(6) - INTERVAL 8 DAY WHERE id = ?", pedido);
        devolver(entrar(), pedido).andExpect(status().isUnprocessableContent());
    }

    @Test
    void linkSomeDaOutboxDepoisDeEnviado() throws Exception {
        pedir(sub, email);
        notificacoes.despachar();
        assertThat(jdbc.queryForObject("SELECT corpo FROM notificacao_loja", String.class)).doesNotContain("token=");
    }

    @Test
    void compradorBaixaEApagaOsPropriosDados() throws Exception {
        long pedido = jdbc.queryForObject("SELECT MAX(id) FROM pedido", Long.class);
        long cliente = jdbc.queryForObject("SELECT MAX(id) FROM cliente_loja", Long.class);
        jdbc.update("UPDATE cliente_loja SET telefone = '11999990000', cpf = '12345678909' WHERE id = ?", cliente);
        jdbc.update("UPDATE pedido SET logradouro_entrega = 'Rua das Flores', municipio_entrega = 'Campinas' WHERE id = ?", pedido);
        String sessao = entrar();

        mvc.perform(get("/api/v1/vitrine/{s}/meus-dados", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cadastro.nome", is("Ana")))
                .andExpect(jsonPath("$.cadastro.cpf", is("12345678909")))
                .andExpect(jsonPath("$.pedidos", hasSize(1)))
                .andExpect(jsonPath("$.pedidos[0].enderecoEntrega", is("Rua das Flores, Campinas")));

        // pedido ainda a caminho: a conta fica
        mvc.perform(delete("/api/v1/vitrine/{s}/minha-conta", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(status().isUnprocessableContent());

        jdbc.update("UPDATE pedido SET situacao = 'ENTREGUE' WHERE id = ?", pedido);
        mvc.perform(delete("/api/v1/vitrine/{s}/minha-conta", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("SELECT nome FROM cliente_loja WHERE id = ?", String.class, cliente)).isEqualTo("Cliente removido");
        assertThat(jdbc.queryForObject("SELECT email FROM cliente_loja WHERE id = ?", String.class, cliente)).doesNotContain(email);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cliente_loja WHERE id = ? AND (cpf IS NOT NULL OR telefone IS NOT NULL)",
                Integer.class, cliente)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notificacao_loja WHERE destinatario = ?", Integer.class, email)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pedido WHERE id = ?", Integer.class, pedido)).isEqualTo(1);
        // a sessão foi apagada junto
        mvc.perform(get("/api/v1/vitrine/{s}/meus-dados", sub).header("X-Sessao-Cliente", sessao))
                .andExpect(status().isUnprocessableContent());
        // o mesmo e-mail não acha mais cadastro
        int antes = mensagens();
        pedir(sub, email);
        assertThat(mensagens()).isEqualTo(antes);
    }
}
