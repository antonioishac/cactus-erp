package br.com.cactusdigital.erp.compras.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.outbox.EnvioContabil;
import br.com.cactusdigital.erp.compras.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import org.mockito.ArgumentCaptor;
import java.util.concurrent.TimeUnit;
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
        // pool menor que o número de recebimentos simultâneos do teste
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 3);
        registry.add("spring.datasource.hikari.connection-timeout", () -> 5000);
    }

    @MockitoBean EstoqueClient estoqueClient;
    @MockitoBean br.com.cactusdigital.erp.compras.client.CadastroClient cadastroClient;
    @MockitoBean FinanceiroClient financeiroClient;
    @MockitoBean EnvioContabil envioContabil;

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
        // 10 unidades pedidas, recebimentos de 4: cabem no máximo 2; com um em processamento os demais levam 409.
        assertThat(recebido).as("quantidade recebida do item").isLessThanOrEqualTo(new BigDecimal("10"));
        assertThat(aceitos).as("recebimentos aceitos").isBetween(1, 2);
        assertThat(recebido).isEqualByComparingTo(BigDecimal.valueOf(4L * aceitos));
    }

    @Test
    void recebimentoDigitadoAtualizaOUltimoPrecoDeCompra() throws Exception {
        long[] ids = pedidoEnviado();

        enviar("/api/v1/recebimentos", recebimento(ids[0], ids[1], "4"));

        org.mockito.Mockito.verify(cadastroClient).atualizarPrecoCompra(org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.argThat(v -> v.compareTo(new BigDecimal("5")) == 0),
                org.mockito.ArgumentMatchers.argThat(v -> v.compareTo(new BigDecimal("5")) == 0));
    }

    @Test
    void chamadaRemotaNaoRetemConexaoEBarraOutroRecebimentoDoMesmoPedido() throws Exception {
        int simultaneos = 4; // um a mais que o pool
        List<long[]> pedidos = new ArrayList<>();
        for (int i = 0; i < simultaneos; i++) {
            pedidos.add(pedidoEnviado());
        }
        CountDownLatch noEstoque = new CountDownLatch(simultaneos);
        CountDownLatch liberar = new CountDownLatch(1);
        doAnswer(chamada -> {
            noEstoque.countDown();
            assertThat(liberar.await(30, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(estoqueClient).registrarEntrada(any());

        ExecutorService pool = Executors.newFixedThreadPool(simultaneos);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (long[] ids : pedidos) {
            respostas.add(pool.submit(() -> codigoDe("/api/v1/recebimentos", recebimento(ids[0], ids[1], "10"))));
        }
        try {
            assertThat(noEstoque.await(20, TimeUnit.SECONDS)).as("todos no estoque ao mesmo tempo").isTrue();
            long[] primeiro = pedidos.getFirst();
            assertThat(codigoDe("/api/v1/recebimentos", recebimento(primeiro[0], primeiro[1], "10"))).isEqualTo(409);
            assertThat(codigoDe("/api/v1/pedidos/" + primeiro[0] + "/cancelar", "{}")).isEqualTo(409);
        } finally {
            liberar.countDown();
        }
        for (Future<Integer> r : respostas) {
            assertThat(r.get()).isEqualTo(201);
        }
        pool.shutdown();
    }

    @Test
    void falhaRemotaCompensaENaoDeixaRecebimentoERepetirUsaAsMesmasChaves() throws Exception {
        long[] ids = pedidoEnviado();
        String corpo = recebimento(ids[0], ids[1], "10");
        // o contas a pagar falha depois de o estoque já ter entrado
        doThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "fora do ar"))
                .doNothing().when(financeiroClient).gerarContasPagar(any());

        assertThat(codigoDe("/api/v1/recebimentos", corpo)).isEqualTo(502);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM recebimento_compra WHERE pedido_id = ?", Integer.class, ids[0]))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT situacao FROM pedido_compra WHERE id = ? AND recebimento_iniciado_em IS NULL "
                + "AND recebimento_pendente_id IS NULL", String.class, ids[0])).isEqualTo("ENVIADO");
        verify(financeiroClient).estornarContasDeCompra(ids[0]);
        var entradas = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        var saidas = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient).registrarSaida(saidas.capture());

        assertThat(codigoDe("/api/v1/recebimentos", corpo)).isEqualTo(201);

        verify(estoqueClient, times(2)).registrarEntrada(entradas.capture());
        var primeira = entradas.getAllValues().getFirst();
        assertThat(entradas.getAllValues().getLast().chaveIdempotencia()).isEqualTo(primeira.chaveIdempotencia());
        assertThat(saidas.getValue().chaveDesfeita()).isEqualTo(primeira.chaveIdempotencia());
        assertThat(saidas.getValue().somenteSeAplicada()).isTrue();
        assertThat(jdbc.queryForObject("SELECT quantidade_recebida FROM pedido_compra_item WHERE id = ?",
                BigDecimal.class, ids[1])).isEqualByComparingTo("10");
    }

    @Test
    void produtoExcluidoERecusadoNoItemENoRecebimentoSemMovimentarNada() throws Exception {
        long[] ids = pedidoEnviado();
        String novo = enviar("/api/v1/pedidos",
                "{\"empresaId\":1,\"tipo\":\"NORMAL\",\"fornecedorId\":1,\"colaboradorId\":1,\"origemTipo\":\"AVULSO\"}");
        when(cadastroClient.buscarProduto(anyLong()))
                .thenThrow(new BusinessException(ComprasErrorCode.PRODUTO_INEXISTENTE));
        clearInvocations(estoqueClient);

        assertThat(codigoDe("/api/v1/pedidos/" + primeiroId(novo, "\"id\":(\\d+)") + "/itens",
                "{\"produtoId\":1,\"quantidade\":1,\"valorUnitario\":5}")).isEqualTo(422);
        assertThat(codigoDe("/api/v1/recebimentos", recebimento(ids[0], ids[1], "10"))).isEqualTo(422);

        verifyNoInteractions(estoqueClient);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM recebimento_compra WHERE pedido_id = ?", Integer.class, ids[0]))
                .isZero();
    }

    private String devolucao(long itemId, String chave) {
        return """
                {"chave":"%s","motivo":"avaria","itens":[{"pedidoCompraItemId":%d,"quantidade":4,"depositoId":1}]}
                """.formatted(chave, itemId);
    }

    private long[] pedidoRecebido() throws Exception {
        long[] ids = pedidoEnviado();
        enviar("/api/v1/recebimentos", recebimento(ids[0], ids[1], "10"));
        when(estoqueClient.buscarDeposito(1L)).thenReturn(new EstoqueClient.Deposito(1L, 1L));
        clearInvocations(estoqueClient, financeiroClient);
        return ids;
    }

    private int devolucoes(long pedidoId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM devolucao_compra WHERE pedido_id = ?", Integer.class, pedidoId);
    }

    @Test
    void estornoDaDevolucaoVoltaEstoqueEAbatimentoELiberaAQuantidade() throws Exception {
        long[] ids = pedidoRecebido();
        String url = "/api/v1/pedidos/" + ids[0] + "/devolucoes";
        when(financeiroClient.abaterDevolucao(any())).thenReturn(new BigDecimal("20"));
        long devolucao = primeiroId(enviar(url, devolucao(ids[1], "e1")), "\"id\":(\\d+)");
        doThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "fora do ar")).doNothing()
                .when(financeiroClient).estornarAbatimentoDevolucao(anyLong(), any(), anyLong(), any());
        String estorno = url + "/" + devolucao + "/estornar";

        assertThat(codigoDe(estorno, "{\"motivo\":\"lancada errado\"}")).isEqualTo(502);
        assertThat(enviar(estorno, "{\"motivo\":\"lancada errado\"}")).contains("\"motivoEstorno\":\"lancada errado\"");
        enviar(estorno, "{\"motivo\":\"de novo\"}"); // já estornada: não repete nada

        var entradas = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        // a recusa do financeiro vem antes do estoque: a mercadoria só volta na tentativa que deu certo
        verify(estoqueClient).registrarEntrada(entradas.capture());
        assertThat(entradas.getValue().quantidade()).isEqualByComparingTo("4");
        verify(financeiroClient, times(2)).estornarAbatimentoDevolucao(anyLong(), any(), anyLong(), any());
        assertThat(codigoDe(url, devolucao(ids[1], "e2").replace("\"quantidade\":4", "\"quantidade\":10"))).isEqualTo(201);
    }

    @Test
    void devolucaoComFalhaNoEstoqueDesfazENaoDeixaRegistro() throws Exception {
        long[] ids = pedidoRecebido();
        doThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_ESTOQUE, "sem resposta"))
                .when(estoqueClient).registrarSaida(any());

        assertThat(codigoDe("/api/v1/pedidos/" + ids[0] + "/devolucoes", devolucao(ids[1], "f1"))).isEqualTo(502);

        var saida = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        var entrada = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient).registrarSaida(saida.capture());
        verify(estoqueClient).registrarEntrada(entrada.capture());
        assertThat(entrada.getValue().chaveDesfeita()).isEqualTo(saida.getValue().chaveIdempotencia());
        assertThat(entrada.getValue().somenteSeAplicada()).isTrue();
        assertThat(devolucoes(ids[0])).isZero();
        verifyNoInteractions(financeiroClient);
    }

    @Test
    void devolucaoComFalhaNoFinanceiroFicaPendenteERepetirUsaOMesmoId() throws Exception {
        long[] ids = pedidoRecebido();
        String url = "/api/v1/pedidos/" + ids[0] + "/devolucoes";
        when(financeiroClient.abaterDevolucao(any()))
                .thenThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "sem resposta"))
                .thenReturn(new BigDecimal("20"));

        assertThat(codigoDe(url, devolucao(ids[1], "a"))).isEqualTo(502);
        assertThat(mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url)
                .with(operador())).andReturn().getResponse().getContentAsString()).isEqualTo("[]");
        // tela reaberta gera outra chave: retoma a mesma devolução
        enviar(url, devolucao(ids[1], "b"));

        var abatimentos = ArgumentCaptor.forClass(br.com.cactusdigital.erp.compras.client.AbaterDevolucaoClientRequest.class);
        verify(financeiroClient, times(2)).abaterDevolucao(abatimentos.capture());
        assertThat(abatimentos.getAllValues().getFirst().devolucaoId())
                .isEqualTo(abatimentos.getAllValues().getLast().devolucaoId());
        assertThat(devolucoes(ids[0])).isEqualTo(1);
        var saidas = ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient, times(2)).registrarSaida(saidas.capture());
        assertThat(saidas.getAllValues().getFirst().chaveIdempotencia())
                .isEqualTo(saidas.getAllValues().getLast().chaveIdempotencia());
    }

    @Test
    void devolucaoEmAndamentoNaoRetemConexaoEReservaAQuantidade() throws Exception {
        long[] ids = pedidoRecebido();
        String url = "/api/v1/pedidos/" + ids[0] + "/devolucoes";
        when(financeiroClient.abaterDevolucao(any())).thenReturn(BigDecimal.ZERO);
        CountDownLatch noEstoque = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        doAnswer(chamada -> {
            noEstoque.countDown();
            assertThat(liberar.await(30, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(estoqueClient).registrarSaida(any());

        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<Integer> primeira = pool.submit(() -> codigoDe(url, devolucao(ids[1], "r1")));
        try {
            assertThat(noEstoque.await(20, TimeUnit.SECONDS)).isTrue();
            assertThat(codigoDe(url, devolucao(ids[1], "r1"))).isEqualTo(409);
            // 4 reservadas: não cabem mais 7
            assertThat(codigoDe(url, devolucao(ids[1], "r2").replace("\"quantidade\":4", "\"quantidade\":7")))
                    .isEqualTo(422);
        } finally {
            liberar.countDown();
        }
        assertThat(primeira.get()).isBetween(200, 201);
        pool.shutdown();
        assertThat(devolucoes(ids[0])).isEqualTo(1);
    }

    @Test
    void encerrarSaldoSemConexaoRetidaEFalhaNoFinanceiroNaoEncerra() throws Exception {
        long[] ids = pedidoEnviado();
        enviar("/api/v1/recebimentos", recebimento(ids[0], ids[1], "4"));
        String url = "/api/v1/pedidos/" + ids[0] + "/encerrar-saldo";
        doThrow(new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_FINANCEIRO, "sem resposta"))
                .when(financeiroClient).gerarContasPagar(any());

        assertThat(codigoDe(url, "{\"motivo\":\"sem estoque\"}")).isEqualTo(502);
        verify(financeiroClient).estornarContasDeCompra(ids[0]);
        assertThat(jdbc.queryForObject("SELECT situacao FROM pedido_compra WHERE id = ? AND recebimento_iniciado_em IS NULL",
                String.class, ids[0])).isEqualTo("PARCIALMENTE_RECEBIDO");

        CountDownLatch noFinanceiro = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        doAnswer(chamada -> {
            noFinanceiro.countDown();
            assertThat(liberar.await(30, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(financeiroClient).gerarContasPagar(any());
        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<Integer> encerrar = pool.submit(() -> codigoDe(url, "{\"motivo\":\"sem estoque\"}"));
        try {
            assertThat(noFinanceiro.await(20, TimeUnit.SECONDS)).isTrue();
            assertThat(codigoDe(url, "{\"motivo\":\"x\"}")).isEqualTo(409);
            assertThat(codigoDe("/api/v1/recebimentos", recebimento(ids[0], ids[1], "6"))).isEqualTo(409);
        } finally {
            liberar.countDown();
        }
        assertThat(encerrar.get()).isEqualTo(200);
        pool.shutdown();
        assertThat(jdbc.queryForObject("SELECT situacao FROM pedido_compra WHERE id = ?", String.class, ids[0]))
                .isEqualTo("RECEBIDO_TOTAL");
    }

    @Test
    void produtoInativoERecusadoEmDocumentoNovo() throws Exception {
        long[] ids = pedidoEnviado();
        String novo = enviar("/api/v1/pedidos",
                "{\"empresaId\":1,\"tipo\":\"NORMAL\",\"fornecedorId\":1,\"colaboradorId\":1,\"origemTipo\":\"AVULSO\"}");
        doThrow(new BusinessException(br.com.cactusdigital.erp.common.exception.ErroComumCode.PRODUTO_INATIVO))
                .when(cadastroClient).exigirProdutosAtivos(any());

        assertThat(codigoDe("/api/v1/pedidos/" + primeiroId(novo, "\"id\":(\\d+)") + "/itens",
                "{\"produtoId\":1,\"quantidade\":1,\"valorUnitario\":5}")).isEqualTo(422);
        // pedido já enviado continua podendo ser recebido
        assertThat(codigoDe("/api/v1/recebimentos", recebimento(ids[0], ids[1], "10"))).isEqualTo(201);
    }

    private int codigoDe(String url, String json) throws Exception {
        return mvc.perform(post(url).with(operador()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse().getStatus();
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
