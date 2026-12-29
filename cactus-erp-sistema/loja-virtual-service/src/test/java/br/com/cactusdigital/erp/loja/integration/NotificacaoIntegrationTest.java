package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.gateway.SimuladorGatewayPagamento;
import br.com.cactusdigital.erp.loja.notificacao.EnviadorEmail;
import br.com.cactusdigital.erp.loja.service.NotificacaoPedidoService;
import java.math.BigDecimal;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mysql.MySQLContainer;

/** Notificações transacionais (outbox) e a corrida pagamento × cancelamento do pedido, com MySQL real. */
@Testcontainers
@SpringBootTest
class NotificacaoIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        // O despachante agendado não pode competir com as chamadas manuais do teste.
        registry.add("cactus.loja.notificacao.dispatch-delay-ms", () -> "3600000");
    }

    @MockitoBean EnviadorEmail enviador;

    @Autowired WebApplicationContext contexto;
    @Autowired JdbcTemplate jdbc;
    @Autowired SimuladorGatewayPagamento simulador;
    @Autowired NotificacaoPedidoService notificacaoService;
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        reset(enviador);
        // Pendentes de testes anteriores não podem contaminar as contagens deste.
        jdbc.update("UPDATE notificacao_loja SET situacao = 'ENVIADA' WHERE situacao = 'PENDENTE'");
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Nt', ?, NOW(6), NOW(6))", "nt" + sufixo);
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

    private static String campo(String json, String regex) {
        Matcher m = Pattern.compile(regex).matcher(json);
        assertThat(m.find()).as(json).isTrue();
        return m.group(1);
    }

    /** Pedido AGUARDANDO_PAGAMENTO com 2 unidades; devolve {token, pedidoId, referenciaDaCobranca}. */
    private String[] pedidoComCobranca(String email) throws Exception {
        String carrinho = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        String token = campo(carrinho, "\"token\":\"([^\"]+)\"");
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":2}")).andExpect(status().isCreated());
        String pedido = mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Maria\",\"email\":\"" + email + "\",\"formaPagamento\":\"PIX\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String pedidoId = campo(pedido, "\"id\":(\\d+)");
        String cobranca = mvc.perform(post("/api/v1/carrinhos/" + token + "/pagamento")).andReturn().getResponse().getContentAsString();
        return new String[] {token, pedidoId, campo(cobranca, "\"referenciaExterna\":\"([^\"]+)\"")};
    }

    private int aprovar(String referencia) throws Exception {
        String corpo = "{\"referencia\":\"" + referencia + "\",\"status\":\"APROVADO\"}";
        return mvc.perform(post("/api/v1/pagamentos/webhook/SIMULADOR").contentType(MediaType.APPLICATION_JSON).content(corpo)
                .header("X-Assinatura", simulador.assinar(corpo))).andReturn().getResponse().getStatus();
    }

    @Test
    void configuracaoDeEmailDaLojaValeNoRegistroENoEnvio() throws Exception {
        jdbc.update("""
                INSERT INTO loja_configuracao (loja_id, email_remetente_nome, email_responder_para, email_copia_lojista,
                    email_confirmacao_cliente, data_criacao, data_atualizacao)
                VALUES (?, 'Minha Loja', 'sac@loja.com', 'dono@loja.com', FALSE, NOW(6), NOW(6))
                """, lojaId);
        String[] p = pedidoComCobranca("config@x.com");
        assertThat(eventos(p[1], "PENDENTE")).containsExactly("NOVO_PEDIDO_LOJISTA");

        assertThat(aprovar(p[2])).isEqualTo(200);
        notificacaoService.despachar();

        verify(enviador).enviar(eq("dono@loja.com"), anyString(), anyString());
        verify(enviador).enviar(eq("config@x.com"), anyString(), anyString(), eq("Minha Loja"), eq("sac@loja.com"));
    }

    private List<String> eventos(String pedidoId, String situacao) {
        return jdbc.queryForList("SELECT evento FROM notificacao_loja WHERE pedido_id = ? AND situacao = ? ORDER BY id",
                String.class, Long.parseLong(pedidoId), situacao);
    }

    @Test
    void marcosDoPedidoGeramAvisosQueODespachanteEnviaUmaVezCada() throws Exception {
        String[] p = pedidoComCobranca("maria@x.com");
        assertThat(eventos(p[1], "PENDENTE")).containsExactly("PEDIDO_CRIADO");

        assertThat(aprovar(p[2])).isEqualTo(200);
        assertThat(eventos(p[1], "PENDENTE")).containsExactly("PEDIDO_CRIADO", "PEDIDO_PAGO");

        assertThat(notificacaoService.despachar()).isEqualTo(2);
        assertThat(eventos(p[1], "ENVIADA")).containsExactly("PEDIDO_CRIADO", "PEDIDO_PAGO");
        verify(enviador, times(2)).enviar(eq("maria@x.com"), anyString(), anyString());

        // Segundo ciclo: nada novo para enviar, e o webhook repetido não duplica o aviso.
        assertThat(aprovar(p[2])).isEqualTo(200);
        assertThat(notificacaoService.despachar()).isZero();
        verify(enviador, times(2)).enviar(eq("maria@x.com"), anyString(), anyString());
    }

    @Test
    void falhaDeEnvioReagendaEAposCincoTentativasViraFalha() throws Exception {
        String[] p = pedidoComCobranca("falha@x.com");
        doThrow(new IllegalStateException("smtp fora do ar")).when(enviador).enviar(eq("falha@x.com"), anyString(), anyString());

        for (int i = 0; i < 4; i++) {
            assertThat(notificacaoService.despachar()).isZero();
            // dentro da espera não há nova tentativa
            assertThat(notificacaoService.despachar()).isZero();
            assertThat(jdbc.queryForObject("SELECT tentativas FROM notificacao_loja WHERE pedido_id = ?", Integer.class,
                    Long.parseLong(p[1]))).isEqualTo(i + 1);
            jdbc.update("UPDATE notificacao_loja SET proxima_tentativa = NOW(6) - INTERVAL 1 DAY WHERE pedido_id = ?", Long.parseLong(p[1]));
        }
        assertThat(eventos(p[1], "PENDENTE")).as("ainda pendente após 4 falhas").containsExactly("PEDIDO_CRIADO");
        notificacaoService.despachar();
        assertThat(eventos(p[1], "FALHA")).containsExactly("PEDIDO_CRIADO");
        assertThat(jdbc.queryForObject("SELECT ultimo_erro FROM notificacao_loja WHERE pedido_id = ?", String.class, Long.parseLong(p[1])))
                .contains("smtp fora do ar");
    }

    @Test
    void cancelarEPagarEmParaleloNuncaDeixamEstoqueInconsistente() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            String[] p = pedidoComCobranca("corrida" + rodada + "@x.com");
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch largada = new CountDownLatch(1);
            Future<Integer> pagar = pool.submit(() -> {
                largada.await();
                return aprovar(p[2]);
            });
            Future<Integer> cancelar = pool.submit(() -> {
                largada.await();
                return mvc.perform(post("/api/v1/pedidos/" + p[1] + "/cancelar")
                                .with(jwt().authorities(new SimpleGrantedAuthority("LOJA_GERENCIAR")))
                                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"teste\"}"))
                        .andReturn().getResponse().getStatus();
            });
            largada.countDown();
            pagar.get();
            cancelar.get();
            pool.shutdown();

            String situacao = jdbc.queryForObject("SELECT situacao FROM pedido WHERE id = ?", String.class, Long.parseLong(p[1]));
            BigDecimal estoque = jdbc.queryForObject("SELECT estoque_quantidade FROM variante_produto_loja WHERE id = ?", BigDecimal.class, varianteId);
            BigDecimal reservado = jdbc.queryForObject("SELECT estoque_reservado FROM variante_produto_loja WHERE id = ?", BigDecimal.class, varianteId);
            assertThat(reservado).as("reserva liberada").isEqualByComparingTo("0");
            if ("CANCELADO".equals(situacao)) {
                assertThat(estoque).as("cancelado devolve tudo").isEqualByComparingTo("10");
            } else {
                assertThat(situacao).isEqualTo("PAGO");
                assertThat(estoque).as("pago debita 2").isEqualByComparingTo("8");
            }
            // Zera para a próxima rodada: devolve o que foi debitado, sem depender do desfecho.
            jdbc.update("UPDATE variante_produto_loja SET estoque_quantidade = 10, estoque_reservado = 0 WHERE id = ?", varianteId);
        }
    }
}
