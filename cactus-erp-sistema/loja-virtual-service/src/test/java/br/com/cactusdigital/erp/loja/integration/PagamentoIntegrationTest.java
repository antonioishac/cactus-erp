package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.gateway.SimuladorGatewayPagamento;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Pagamento online com MySQL real: cobrança idempotente, webhook assinado, idempotente e seguro sob concorrência. */
@Testcontainers
@SpringBootTest
class PagamentoIntegrationTest {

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
    @org.springframework.test.context.bean.override.mockito.MockitoSpyBean SimuladorGatewayPagamento simulador;
    @Autowired br.com.cactusdigital.erp.loja.service.PedidoExpiracaoService expiracao;
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Pg', ?, NOW(6), NOW(6))",
                "pg" + sufixo);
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

    private static long id(String json) {
        Matcher m = Pattern.compile("\"id\":(\\d+)").matcher(json);
        assertThat(m.find()).as(json).isTrue();
        return Long.parseLong(m.group(1));
    }

    private static String texto(String json, String campo) {
        Matcher m = Pattern.compile("\"" + campo + "\":\"([^\"]+)\"").matcher(json);
        assertThat(m.find()).as(json).isTrue();
        return m.group(1);
    }

    /** Carrinho com 2 unidades, já finalizado (pedido AGUARDANDO_PAGAMENTO); devolve {token, pedidoId}. */
    private String[] pedidoAguardando() throws Exception {
        String carrinho = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String token = texto(carrinho, "token");
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":2}")).andExpect(status().isCreated());
        String pedido = mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Comprador\",\"email\":\"c@x.com\",\"formaPagamento\":\"PIX\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new String[] {token, String.valueOf(id(pedido))};
    }

    private int webhook(String corpo, String assinatura) throws Exception {
        var req = post("/api/v1/pagamentos/webhook/SIMULADOR").contentType(MediaType.APPLICATION_JSON).content(corpo);
        if (assinatura != null) {
            req = req.header("X-Assinatura", assinatura);
        }
        return mvc.perform(req).andReturn().getResponse().getStatus();
    }

    private String evento(String referencia, String status) {
        return "{\"referencia\":\"" + referencia + "\",\"status\":\"" + status + "\"}";
    }

    private String situacaoPedido(String pedidoId) {
        return jdbc.queryForObject("SELECT situacao FROM pedido WHERE id = ?", String.class, Long.parseLong(pedidoId));
    }

    private BigDecimal estoque() {
        return jdbc.queryForObject("SELECT estoque_quantidade FROM variante_produto_loja WHERE id = ?", BigDecimal.class, varianteId);
    }

    @Test
    void iniciarPagamentoEIdempotenteEWebhookAprovadoPagaOPedidoUmaVezSo() throws Exception {
        String[] p = pedidoAguardando();
        String r1 = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String r2 = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String referencia = texto(r1, "referenciaExterna");
        assertThat(texto(r2, "referenciaExterna")).as("segunda chamada devolve a mesma cobrança").isEqualTo(referencia);

        String corpo = evento(referencia, "APROVADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(200);
        assertThat(situacaoPedido(p[1])).isEqualTo("PAGO");
        assertThat(estoque()).as("estoque debitado").isEqualByComparingTo("8");

        assertThat(webhook(corpo, simulador.assinar(corpo))).as("webhook repetido").isEqualTo(200);
        assertThat(estoque()).as("não debita de novo").isEqualByComparingTo("8");
    }

    @Test
    void pixVencidoPeloRelogioAntesDoJobGeraNovoPixAoReiniciar() throws Exception {
        String[] p = pedidoAguardando();
        String r1 = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String referencia = texto(r1, "referenciaExterna");
        // vence o PIX sem esperar o job por minuto (ainda PENDENTE no banco)
        jdbc.update("UPDATE pagamento_pedido SET expira_em = DATE_SUB(NOW(6), INTERVAL 1 MINUTE) WHERE referencia_externa = ?", referencia);

        String r2 = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(texto(r2, "referenciaExterna")).as("novo PIX, não o vencido").isNotEqualTo(referencia);
        assertThat(texto(r2, "situacao")).isEqualTo("PENDENTE");
        assertThat(jdbc.queryForObject("SELECT situacao FROM pagamento_pedido WHERE referencia_externa = ?", String.class, referencia))
                .isEqualTo("EXPIRADO");
    }

    @Test
    void webhookComAssinaturaInvalidaOuAusenteRetorna401SemAlterarNada() throws Exception {
        String[] p = pedidoAguardando();
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        String corpo = evento(texto(r, "referenciaExterna"), "APROVADO");
        assertThat(webhook(corpo, "assinatura-errada")).isEqualTo(401);
        assertThat(webhook(corpo, null)).isEqualTo(401);
        assertThat(situacaoPedido(p[1])).isEqualTo("AGUARDANDO_PAGAMENTO");
        assertThat(estoque()).isEqualByComparingTo("10");
    }

    @Test
    void webhookRecusadoNaoPagaEPermiteNovaCobranca() throws Exception {
        String[] p = pedidoAguardando();
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        String referencia = texto(r, "referenciaExterna");
        String corpo = evento(referencia, "RECUSADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(200);
        assertThat(situacaoPedido(p[1])).isEqualTo("AGUARDANDO_PAGAMENTO");

        String nova = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(texto(nova, "referenciaExterna")).isNotEqualTo(referencia);
    }

    @Test
    void webhookDeReferenciaDesconhecidaRetorna404() throws Exception {
        String corpo = evento("SIM-nao-existe", "APROVADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(404);
    }

    @Test
    void webhooksAprovadosSimultaneosDebitamOEstoqueUmaVezSo() throws Exception {
        String[] p = pedidoAguardando();
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        String corpo = evento(texto(r, "referenciaExterna"), "APROVADO");
        String assinatura = simulador.assinar(corpo);

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return webhook(corpo, assinatura);
            }));
        }
        largada.countDown();
        for (Future<Integer> f : respostas) {
            assertThat(f.get()).as("webhook concorrente").isEqualTo(200);
        }
        pool.shutdown();

        assertThat(situacaoPedido(p[1])).isEqualTo("PAGO");
        assertThat(estoque()).as("debitado uma vez só").isEqualByComparingTo("8");
    }

    @Test
    void inicioSimultaneoDoPagamentoGeraUmaCobrancaSo() throws Exception {
        String[] p = pedidoAguardando();
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Integer>> respostas = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            respostas.add(pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getStatus();
            }));
        }
        largada.countDown();
        for (Future<Integer> f : respostas) {
            assertThat(f.get()).isEqualTo(201);
        }
        pool.shutdown();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pagamento_pedido WHERE pedido_id = ?", Integer.class,
                Long.parseLong(p[1]))).isEqualTo(1);
    }

    private int cancelar(String pedidoId) throws Exception {
        return mvc.perform(post("/api/v1/pedidos/" + pedidoId + "/cancelar")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt()
                                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("LOJA_GERENCIAR")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"teste\"}"))
                .andReturn().getResponse().getStatus();
    }

    private String situacaoPagamento(String pedidoId) {
        return jdbc.queryForObject("SELECT situacao FROM pagamento_pedido WHERE pedido_id = ? ORDER BY id DESC LIMIT 1",
                String.class, Long.parseLong(pedidoId));
    }

    @Test
    void cancelarPedidoJaPagoReembolsaODinheiroEDevolveOEstoque() throws Exception {
        String[] p = pedidoAguardando();
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        String corpo = evento(texto(r, "referenciaExterna"), "APROVADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(200);
        assertThat(estoque()).isEqualByComparingTo("8");

        assertThat(cancelar(p[1])).isEqualTo(200);
        assertThat(situacaoPedido(p[1])).isEqualTo("CANCELADO");
        assertThat(situacaoPagamento(p[1])).isEqualTo("REEMBOLSADO");
        assertThat(estoque()).as("estoque devolvido").isEqualByComparingTo("10");
    }

    @Test
    void aprovacaoQueChegaDepoisDoCancelamentoEhReembolsadaEOPedidoContinuaCancelado() throws Exception {
        String[] p = pedidoAguardando();
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        String referencia = texto(r, "referenciaExterna");
        assertThat(cancelar(p[1])).isEqualTo(200);
        assertThat(situacaoPagamento(p[1])).as("cancelar antes de pagar não reembolsa nada").isEqualTo("PENDENTE");

        String corpo = evento(referencia, "APROVADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(200);
        assertThat(situacaoPedido(p[1])).isEqualTo("CANCELADO");
        assertThat(situacaoPagamento(p[1])).isEqualTo("REEMBOLSADO");
        assertThat(estoque()).as("sem baixa de estoque").isEqualByComparingTo("10");
    }

    @Test
    void falhaNoReembolsoImpedeOCancelamentoEMantemOPedidoPago() throws Exception {
        String[] p = pedidoAguardando();
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated());
        jdbc.update("UPDATE pagamento_pedido SET referencia_externa = ? WHERE pedido_id = ?", "SIM-FALHA-" + p[1], Long.parseLong(p[1]));
        String corpo = evento("SIM-FALHA-" + p[1], "APROVADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(200);

        assertThat(cancelar(p[1])).isEqualTo(502);
        assertThat(situacaoPedido(p[1])).as("não cancela sem reembolsar").isEqualTo("PAGO");
        assertThat(situacaoPagamento(p[1])).isEqualTo("APROVADO");
        assertThat(estoque()).isEqualByComparingTo("8");
    }

    private String[] pedidoPago() throws Exception {
        String[] p = pedidoAguardando();
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        String corpo = evento(texto(r, "referenciaExterna"), "APROVADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(200);
        return p;
    }

    @Test
    void reembolsoVaiAoGatewayForaDeTransacao() throws Exception {
        String[] p = pedidoPago();
        var emTransacao = new java.util.concurrent.atomic.AtomicBoolean(true);
        org.mockito.Mockito.doAnswer(i -> {
            emTransacao.set(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return null;
        }).when(simulador).reembolsar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());

        assertThat(cancelar(p[1])).isEqualTo(200);
        assertThat(emTransacao).isFalse();
        assertThat(situacaoPagamento(p[1])).isEqualTo("REEMBOLSADO");
    }

    @Test
    void reembolsoJaConfirmadoPeloGatewayNaoEhEnviadoDeNovo() throws Exception {
        String[] p = pedidoPago();
        // o gateway devolveu o dinheiro e o processo caiu antes de gravar o cancelamento
        gravarReembolso(p[1], "CONFIRMADO");

        assertThat(cancelar(p[1])).isEqualTo(200);
        org.mockito.Mockito.verify(simulador, org.mockito.Mockito.never()).reembolsar(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString());
        assertThat(situacaoPagamento(p[1])).isEqualTo("REEMBOLSADO");
        assertThat(situacaoPedido(p[1])).isEqualTo("CANCELADO");
    }

    @Test
    void reembolsoEmVooBloqueiaOutraTentativa() throws Exception {
        String[] p = pedidoPago();
        gravarReembolso(p[1], "ENVIANDO");

        assertThat(cancelar(p[1])).isEqualTo(409);
        org.mockito.Mockito.verify(simulador, org.mockito.Mockito.never()).reembolsar(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyString());
        assertThat(situacaoPedido(p[1])).isEqualTo("PAGO");
    }

    private void gravarReembolso(String pedidoId, String situacao) {
        jdbc.update("""
                INSERT INTO reembolso_gateway (pagamento_id, pedido_id, ja_reembolsado, valor, situacao, atualizado_em)
                SELECT id, pedido_id, 0, valor, ?, ? FROM pagamento_pedido WHERE pedido_id = ?
                """, situacao, java.sql.Timestamp.from(java.time.Instant.now()), Long.parseLong(pedidoId));
    }

    @Test
    void pedidoSemPagamentoExpiraELiberaAReservaMasPedidoPagoNaoEhTocado() throws Exception {
        String[] semPagar = pedidoAguardando();
        BigDecimal reservadoAntes = jdbc.queryForObject(
                "SELECT estoque_reservado FROM variante_produto_loja WHERE id = ?", BigDecimal.class, varianteId);
        assertThat(reservadoAntes).as("checkout reservou").isEqualByComparingTo("2");

        String[] pago = pedidoAguardando();
        String r = mvc.perform(post("/api/v1/carrinhos/" + pago[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        String corpo = evento(texto(r, "referenciaExterna"), "APROVADO");
        assertThat(webhook(corpo, simulador.assinar(corpo))).isEqualTo(200);

        int cancelados = expiracao.expirarCriadosAntesDe(java.time.Instant.now().plusSeconds(60));
        assertThat(cancelados).as("inclui pedidos pendentes deixados por outros testes da classe").isGreaterThanOrEqualTo(1);
        assertThat(situacaoPedido(semPagar[1])).isEqualTo("CANCELADO");
        assertThat(situacaoPedido(pago[1])).isEqualTo("PAGO");
        assertThat(jdbc.queryForObject("SELECT estoque_reservado FROM variante_produto_loja WHERE id = ?", BigDecimal.class, varianteId))
                .as("reserva do pedido expirado liberada").isEqualByComparingTo("0");
        assertThat(expiracao.expirarCriadosAntesDe(java.time.Instant.now().plusSeconds(60))).as("idempotente").isZero();
    }

    @Test
    void falhaDoGatewayNaoDeixaCobrancaENovaTentativaCobraSemTransacaoAberta() throws Exception {
        String[] p = pedidoAguardando();
        org.mockito.Mockito.doThrow(new IllegalStateException("gateway fora"))
                .when(simulador).cobrar(org.mockito.ArgumentMatchers.any());
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isBadGateway());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pagamento_pedido WHERE pedido_id = ?", Integer.class,
                Long.parseLong(p[1]))).isZero();
        assertThat(situacaoPedido(p[1])).isEqualTo("AGUARDANDO_PAGAMENTO");

        var semTransacao = new java.util.concurrent.atomic.AtomicBoolean();
        org.mockito.Mockito.doAnswer(chamada -> {
            semTransacao.set(!org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
            return chamada.callRealMethod();
        }).when(simulador).cobrar(org.mockito.ArgumentMatchers.any());
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated());
        assertThat(semTransacao).isTrue();
    }
}
