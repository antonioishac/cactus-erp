package br.com.cactusdigital.erp.compras.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.compras.client.ContabilidadeClient;
import br.com.cactusdigital.erp.compras.client.EstoqueClient;
import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import java.math.BigDecimal;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Recebimento de pedido de compra com MySQL real (estoque/financeiro/contabilidade mockados): nunca receber mais que o pedido. */
@Testcontainers
@SpringBootTest
class RecebimentoCompraIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @MockitoBean EstoqueClient estoqueClient;
    @MockitoBean FinanceiroClient financeiroClient;
    @MockitoBean ContabilidadeClient contabilidadeClient;

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    MockMvc mvc;

    @BeforeEach
    void montarMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static volatile long empresaDoToken = 1L;

    @org.junit.jupiter.api.AfterEach
    void voltarEmpresa() {
        empresaDoToken = 1L;
    }

    private static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", empresaDoToken)).authorities(
                new SimpleGrantedAuthority("COMPRAS_GERENCIAR"), new SimpleGrantedAuthority("COMPRAS_RECEBER"),
                new SimpleGrantedAuthority("COMPRAS_CONSULTAR"));
    }

    private String enviar(String url, String json) throws Exception {
        return mvc.perform(post(url).with(operador()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }

    private static long primeiroId(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        assertThat(m.find()).as("id em %s", json).isTrue();
        return Long.parseLong(m.group(1));
    }

    /** Pedido avulso ENVIADO com um item de 10 unidades; devolve {pedidoId, itemId}. */
    private long[] pedidoEnviado() throws Exception {
        String pedido = enviar("/api/v1/pedidos", """
                {"empresaId":1,"tipo":"NORMAL","fornecedorId":1,"colaboradorId":1,"origemTipo":"AVULSO"}
                """);
        long pedidoId = primeiroId(pedido, "\"id\":(\\d+)");
        enviar("/api/v1/pedidos/" + pedidoId + "/itens", "{\"produtoId\":1,\"quantidade\":10,\"valorUnitario\":5.00}");
        long itemId = jdbc.queryForObject("SELECT id FROM pedido_compra_item WHERE pedido_id = ?", Long.class, pedidoId);
        enviar("/api/v1/pedidos/" + pedidoId + "/enviar", "{}");
        return new long[] {pedidoId, itemId};
    }

    private String recebimento(long pedidoId, long itemId, String quantidade) {
        return """
                {"pedidoId":%d,"dataRecebimento":"2026-12-10","itens":[{"pedidoCompraItemId":%d,"quantidadeRecebida":%s,"depositoId":1}]}
                """.formatted(pedidoId, itemId, quantidade);
    }

    @Test
    void recebimentosSimultaneosNuncaSomamMaisQueOPedido() throws Exception {
        long[] ids = pedidoEnviado();
        String corpo = recebimento(ids[0], ids[1], "4");

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/recebimentos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo)).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        int aceitos = 0;
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            if (codigo == 201) {
                aceitos++;
            } else {
                // Perdedoras recebem erro de negócio limpo (excede o pedido / pedido já recebido), nunca 500 por deadlock.
                assertThat(codigo).as("status de recebimento rejeitado").isIn(409, 422);
            }
        }
        pool.shutdown();

        BigDecimal recebido = jdbc.queryForObject(
                "SELECT quantidade_recebida FROM pedido_compra_item WHERE id = ?", BigDecimal.class, ids[1]);
        // 10 unidades pedidas, recebimentos de 4: só cabem 2 (8); o terceiro excederia o pedido.
        assertThat(recebido).as("quantidade recebida do item").isLessThanOrEqualTo(new BigDecimal("10"));
        assertThat(aceitos).as("recebimentos aceitos").isEqualTo(2);
    }

    @Test
    void devolucaoBaixaEstoqueUmaVezSoENuncaAcimaDoRecebido() throws Exception {
        long[] ids = pedidoEnviado();
        String url = "/api/v1/pedidos/" + ids[0] + "/devolucoes";
        String corpo = """
                {"chave":"k1","motivo":"avaria","itens":[{"pedidoCompraItemId":%d,"quantidade":4,"depositoId":1}]}
                """.formatted(ids[1]);
        org.mockito.Mockito.when(estoqueClient.buscarDeposito(1L)).thenReturn(new EstoqueClient.Deposito(1L, 1L));
        org.mockito.Mockito.when(financeiroClient.abaterDevolucao(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new BigDecimal("15"));
        // sem contas a pagar (pedido ainda não fechado) não devolve
        mvc.perform(post(url).with(operador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isConflict());
        enviar("/api/v1/recebimentos", recebimento(ids[0], ids[1], "10"));
        org.mockito.Mockito.clearInvocations(estoqueClient);

        String primeira = enviar(url, corpo);
        String repetida = enviar(url, corpo);

        assertThat(primeira).containsPattern("\"valorTotal\":20(\\.0+)?,").containsPattern("\"valorCredito\":5(\\.0+)?,");
        assertThat(primeiroId(repetida, "\"id\":(\\d+)")).isEqualTo(primeiroId(primeira, "\"id\":(\\d+)"));
        org.mockito.Mockito.verify(estoqueClient, org.mockito.Mockito.times(1))
                .registrarSaida(org.mockito.ArgumentMatchers.any());
        mvc.perform(post(url).with(operador()).contentType(MediaType.APPLICATION_JSON)
                .content(corpo.replace("k1", "k2").replace("\"quantidade\":4", "\"quantidade\":7")))
                .andExpect(status().isUnprocessableEntity());
        empresaDoToken = 2L;
        mvc.perform(post(url).with(operador()).contentType(MediaType.APPLICATION_JSON).content(corpo.replace("k1", "k3")))
                .andExpect(status().isNotFound());
    }

    @Test
    void linkDeCotacaoMostraSoOProprioEPodeSerRevogado() throws Exception {
        jdbc.update("INSERT INTO requisicao_compra (empresa_id, colaborador_id, tipo, situacao, data_requisicao, data_criacao, data_atualizacao) "
                + "VALUES (1, 1, 'INTERNA', 'ABERTA', CURDATE(), NOW(), NOW())");
        long requisicao = jdbc.queryForObject("SELECT MAX(id) FROM requisicao_compra", Long.class);
        jdbc.update("INSERT INTO requisicao_compra_item (requisicao_id, produto_id, quantidade, data_criacao, data_atualizacao) "
                + "VALUES (?, 9, 3, NOW(), NOW())", requisicao);
        long cotacao = primeiroId(enviarComo("/api/v1/cotacoes", "{\"requisicaoId\":" + requisicao + "}"), "\"id\":(\\d+)");
        long fornecedor = primeiroId(enviarComo("/api/v1/cotacoes/" + cotacao + "/fornecedores", "{\"fornecedorId\":5}"),
                "\"id\":(\\d+)");
        String link = "/api/v1/cotacoes/" + cotacao + "/fornecedores/" + fornecedor + "/link";
        Matcher m = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(enviarComo(link, "{}"));
        assertThat(m.find()).isTrue();
        String publica = "/api/v1/publico/cotacao/" + m.group(1);
        String resposta = "{\"itens\":[{\"produtoId\":9,\"valorUnitario\":2.5}]}";

        mvc.perform(post(publica).contentType(MediaType.APPLICATION_JSON).content(resposta)).andExpect(status().isOk());
        mvc.perform(post(publica).contentType(MediaType.APPLICATION_JSON).content(resposta)).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT valor_total FROM fornecedor_cotacao WHERE id = ?", BigDecimal.class, fornecedor))
                .isEqualByComparingTo("7.5");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM fornecedor_cotacao_item WHERE fornecedor_cotacao_id = ?",
                Integer.class, fornecedor)).isEqualTo(1);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete(link).with(cotador())).andExpect(status().isNoContent());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(publica))
                .andExpect(status().isNotFound());
    }

    private static RequestPostProcessor cotador() {
        return jwt().jwt(j -> j.claim("usuarioId", 1L).claim("empresaId", 1L))
                .authorities(new SimpleGrantedAuthority("COMPRAS_COTAR"));
    }

    private String enviarComo(String url, String json) throws Exception {
        return mvc.perform(post(url).with(cotador()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void pendentesDescontamORecebidoEIgnoramRascunho() throws Exception {
        empresaDoToken = 7L;
        String pedido = enviar("/api/v1/pedidos", """
                {"empresaId":7,"tipo":"NORMAL","fornecedorId":1,"colaboradorId":1,"origemTipo":"AVULSO"}
                """);
        long pedidoId = primeiroId(pedido, "\"id\":(\\d+)");
        enviar("/api/v1/pedidos/" + pedidoId + "/itens", "{\"produtoId\":42,\"quantidade\":10,\"valorUnitario\":5.00}");
        var consulta = org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/pedidos/pendentes").param("empresaId", "7").with(operador());
        assertThat(mvc.perform(consulta).andReturn().getResponse().getContentAsString()).isEqualTo("[]");

        enviar("/api/v1/pedidos/" + pedidoId + "/enviar", "{}");
        long itemId = jdbc.queryForObject("SELECT id FROM pedido_compra_item WHERE pedido_id = ?", Long.class, pedidoId);
        enviar("/api/v1/recebimentos", recebimento(pedidoId, itemId, "4"));

        String depois = mvc.perform(consulta).andReturn().getResponse().getContentAsString();
        assertThat(depois).contains("\"produtoId\":42").containsPattern("\"quantidade\":6(\\.0+)?,");
    }

    @Test
    void prazoDeEntregaEAMediaDoPrimeiroRecebimentoDeCadaPedido() throws Exception {
        empresaDoToken = 8L;
        for (String[] caso : new String[][] {{"2026-12-01", "2026-12-05"}, {"2026-12-01", "2026-12-10"}}) {
            long pedidoId = primeiroId(enviar("/api/v1/pedidos", """
                    {"empresaId":8,"tipo":"NORMAL","fornecedorId":1,"colaboradorId":1,"origemTipo":"AVULSO","dataPedido":"%s"}
                    """.formatted(caso[0])), "\"id\":(\\d+)");
            enviar("/api/v1/pedidos/" + pedidoId + "/itens", "{\"produtoId\":77,\"quantidade\":10,\"valorUnitario\":5.00}");
            long itemId = jdbc.queryForObject("SELECT id FROM pedido_compra_item WHERE pedido_id = ?", Long.class, pedidoId);
            enviar("/api/v1/pedidos/" + pedidoId + "/enviar", "{}");
            enviar("/api/v1/recebimentos", recebimento(pedidoId, itemId, "4").replace("2026-12-10", caso[1]));
            // o segundo recebimento parcial não conta
            enviar("/api/v1/recebimentos", recebimento(pedidoId, itemId, "1").replace("2026-12-10", "2026-12-20"));
        }

        String resposta = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/v1/pedidos/prazos").param("empresaId", "8").with(operador())).andReturn().getResponse().getContentAsString();

        // (4 + 9) / 2 = 6,5, arredondado para cima
        assertThat(resposta).isEqualTo("[{\"produtoId\":77,\"dias\":7,\"pedidos\":2}]");
    }

    @Test
    void cancelamentosSimultaneosAceitamApenasUm() throws Exception {
        long[] ids = pedidoEnviado();
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/pedidos/" + ids[0] + "/cancelar").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        int aceitos = 0;
        for (Future<Integer> r : respostas) {
            int codigo = r.get();
            if (codigo == 200) {
                aceitos++;
            } else {
                assertThat(codigo).as("cancelamento rejeitado").isIn(409, 422);
            }
        }
        pool.shutdown();
        assertThat(aceitos).as("cancelamentos aceitos").isEqualTo(1);
    }

    @Test
    void cancelarEReceberEmParaleloNuncaDeixamPedidoCanceladoComRecebimento() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            long[] ids = pedidoEnviado();
            String corpo = recebimento(ids[0], ids[1], "10");
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch largada = new CountDownLatch(1);
            Future<Integer> receber = pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/recebimentos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo)).andReturn().getResponse().getStatus();
            });
            Future<Integer> cancelar = pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/pedidos/" + ids[0] + "/cancelar").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn().getResponse().getStatus();
            });
            largada.countDown();
            int codReceber = receber.get();
            int codCancelar = cancelar.get();
            pool.shutdown();

            String situacao = jdbc.queryForObject("SELECT situacao FROM pedido_compra WHERE id = ?", String.class, ids[0]);
            BigDecimal recebido = jdbc.queryForObject(
                    "SELECT quantidade_recebida FROM pedido_compra_item WHERE id = ?", BigDecimal.class, ids[1]);
            assertThat(codReceber).isIn(201, 409, 422);
            assertThat(codCancelar).isIn(200, 409, 422);
            if ("CANCELADO".equals(situacao)) {
                assertThat(recebido).as("cancelado não pode ter recebimento").isEqualByComparingTo("0");
            } else {
                assertThat(situacao).isEqualTo("RECEBIDO_TOTAL");
                assertThat(recebido).isEqualByComparingTo("10");
            }
        }
    }
}
