package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.gateway.SimuladorGatewayPagamento;
import br.com.cactusdigital.erp.loja.notificacao.EnviadorEmail;
import br.com.cactusdigital.erp.loja.service.NotificacaoPedidoService;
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

/** Rastreio: código informado no envio, acompanhamento público sem dados pessoais e aviso por e-mail. */
@Testcontainers
@SpringBootTest
class RastreioPedidoIntegrationTest {

    @Container
    static final MySQLContainer MYSQL = new MySQLContainer("mysql:8.0.22");

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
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
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja Rs', ?, NOW(6), NOW(6))", "rs" + sufixo);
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

    private org.springframework.test.web.servlet.request.RequestPostProcessor lojista() {
        return jwt().authorities(new SimpleGrantedAuthority("LOJA_GERENCIAR"), new SimpleGrantedAuthority("LOJA_CONSULTAR"));
    }

    /** Pedido pago (EM_SEPARACAO) e o token do carrinho; devolve {token, pedidoId}. */
    private String[] pedidoPagoEmSeparacao() throws Exception {
        String carrinho = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString();
        String token = campo(carrinho, "\"token\":\"([^\"]+)\"");
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":1}")).andExpect(status().isCreated());
        String pedido = mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Maria\",\"email\":\"maria@x.com\",\"cpf\":\"12345678909\",\"formaPagamento\":\"PIX\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String pedidoId = campo(pedido, "\"id\":(\\d+)");
        String cobranca = mvc.perform(post("/api/v1/carrinhos/" + token + "/pagamento")).andReturn().getResponse().getContentAsString();
        String corpo = "{\"referencia\":\"" + campo(cobranca, "\"referenciaExterna\":\"([^\"]+)\"") + "\",\"status\":\"APROVADO\"}";
        mvc.perform(post("/api/v1/pagamentos/webhook/SIMULADOR").contentType(MediaType.APPLICATION_JSON).content(corpo)
                .header("X-Assinatura", simulador.assinar(corpo))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/pedidos/" + pedidoId + "/marcar-em-separacao").with(lojista())).andExpect(status().isOk());
        return new String[] {token, pedidoId};
    }

    @Test
    void envioComRastreioApareceNoAcompanhamentoPublicoSemDadosPessoaisENoEmail() throws Exception {
        String[] p = pedidoPagoEmSeparacao();
        mvc.perform(post("/api/v1/pedidos/" + p[1] + "/marcar-enviado").with(lojista())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"transportadora\":\"Correios\",\"codigoRastreio\":\"BR123456789XX\"}"))
                .andExpect(status().isOk());

        String json = mvc.perform(get("/api/v1/carrinhos/" + p[0] + "/acompanhamento"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json).contains("\"situacao\":\"ENVIADO\"", "\"codigoRastreio\":\"BR123456789XX\"", "\"transportadora\":\"Correios\"");
        assertThat(json).doesNotContain("12345678909", "maria@x.com", "Maria");

        String corpoEmail = jdbc.queryForObject("SELECT corpo FROM notificacao_loja WHERE pedido_id = ? AND evento = 'PEDIDO_ENVIADO'",
                String.class, Long.parseLong(p[1]));
        assertThat(corpoEmail).contains("BR123456789XX").contains("Correios");
    }

    @Test
    void envioSemCorpoContinuaFuncionandoESemRastreio() throws Exception {
        String[] p = pedidoPagoEmSeparacao();
        mvc.perform(post("/api/v1/pedidos/" + p[1] + "/marcar-enviado").with(lojista())).andExpect(status().isOk());

        String json = mvc.perform(get("/api/v1/carrinhos/" + p[0] + "/acompanhamento"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json).contains("\"situacao\":\"ENVIADO\"", "\"codigoRastreio\":null");
    }

    @Test
    void tokenInexistenteDa404() throws Exception {
        mvc.perform(get("/api/v1/carrinhos/inexistente/acompanhamento")).andExpect(status().isNotFound());
    }
}
