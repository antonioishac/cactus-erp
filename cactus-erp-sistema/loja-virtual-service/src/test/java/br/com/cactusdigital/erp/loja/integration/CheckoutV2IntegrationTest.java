package br.com.cactusdigital.erp.loja.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.com.cactusdigital.erp.loja.gateway.SimuladorGatewayPagamento;
import br.com.cactusdigital.erp.loja.pagamento.boleto.BoletoBancario;
import br.com.cactusdigital.erp.loja.pagamento.pix.PixBrCode;
import br.com.cactusdigital.erp.loja.service.PagamentoExpiracaoService;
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

/** Checkout v2 com MySQL real: PIX (BR Code, QR, expiração, webhook), cartão (token, parcelas, antifraude), boleto, reembolso. */
@Testcontainers
@SpringBootTest
class CheckoutV2IntegrationTest {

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
    @Autowired SimuladorGatewayPagamento simulador;
    @Autowired PagamentoExpiracaoService expiracao;
    @Autowired
    br.com.cactusdigital.erp.loja.service.PedidoExpiracaoService expiracaoPedido;
    MockMvc mvc;
    long lojaId;
    long varianteId;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        String sufixo = String.valueOf(System.nanoTime());
        jdbc.update("INSERT INTO loja (nome, subdominio, data_criacao, data_atualizacao) VALUES ('Loja V2', ?, NOW(6), NOW(6))", "v2" + sufixo);
        lojaId = jdbc.queryForObject("SELECT MAX(id) FROM loja", Long.class);
        jdbc.update("INSERT INTO categoria_loja (loja_id, nome, data_criacao, data_atualizacao) VALUES (?, 'C', NOW(6), NOW(6))", lojaId);
        long categoria = jdbc.queryForObject("SELECT MAX(id) FROM categoria_loja", Long.class);
        jdbc.update("INSERT INTO produto_loja (loja_id, categoria_loja_id, nome, data_criacao, data_atualizacao) VALUES (?, ?, 'P', NOW(6), NOW(6))",
                lojaId, categoria);
        long produto = jdbc.queryForObject("SELECT MAX(id) FROM produto_loja", Long.class);
        jdbc.update("""
                INSERT INTO variante_produto_loja (produto_loja_id, sku, preco_venda, estoque_quantidade, ncm, data_criacao, data_atualizacao)
                VALUES (?, ?, 100.00, 50, '61091000', NOW(6), NOW(6))
                """, produto, "SKU" + sufixo);
        varianteId = jdbc.queryForObject("SELECT MAX(id) FROM variante_produto_loja", Long.class);
    }

    private static String texto(String json, String campo) {
        Matcher m = Pattern.compile("\"" + campo + "\":\"([^\"]+)\"").matcher(json);
        assertThat(m.find()).as(campo + " em " + json).isTrue();
        return m.group(1);
    }

    private static long numero(String json, String campo) {
        Matcher m = Pattern.compile("\"" + campo + "\":(\\d+)").matcher(json);
        assertThat(m.find()).as(campo + " em " + json).isTrue();
        return Long.parseLong(m.group(1));
    }

    /** Carrinho com {@code qtd} unidades de R$ 100 já finalizado na forma dada; devolve {token, pedidoId}. */
    private String[] pedido(int qtd, String forma, String email) throws Exception {
        String carrinho = mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String token = texto(carrinho, "token");
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":" + qtd + "}")).andExpect(status().isCreated());
        String ped = mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Comprador Teste\",\"email\":\"" + email + "\",\"formaPagamento\":\"" + forma + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new String[] {token, String.valueOf(numero(ped, "id"))};
    }

    private String pedidoSituacao(String pedidoId) {
        return jdbc.queryForObject("SELECT situacao FROM pedido WHERE id = ?", String.class, Long.parseLong(pedidoId));
    }

    private int webhook(String corpo, String assinatura) throws Exception {
        var req = post("/api/v1/pagamentos/webhook/SIMULADOR").contentType(MediaType.APPLICATION_JSON).content(corpo);
        if (assinatura != null) {
            req = req.header("X-Assinatura", assinatura);
        }
        return mvc.perform(req).andReturn().getResponse().getStatus();
    }

    private int aprovarPorWebhook(String referencia) throws Exception {
        String corpo = "{\"referencia\":\"" + referencia + "\",\"status\":\"APROVADO\"}";
        return webhook(corpo, simulador.assinar(corpo));
    }

    private String token(String numeroCartao) throws Exception {
        String r = mvc.perform(post("/api/v1/pagamentos/cartao/tokens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"numero\":\"" + numeroCartao + "\",\"titular\":\"Fulano de Tal\",\"validadeMes\":12,\"validadeAno\":2032,\"cvv\":\"123\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(r).doesNotContain(numeroCartao).doesNotContain("123\"");
        return texto(r, "token");
    }

    @Test
    void complementosRecalculamPrecoELojaFechadaBloqueia() throws Exception {
        long produto = jdbc.queryForObject("SELECT produto_loja_id FROM variante_produto_loja WHERE id = ?", Long.class, varianteId);
        jdbc.update("INSERT INTO grupo_opcao (produto_loja_id, nome, min_escolhas, max_escolhas, regra_preco, ordem, data_criacao, data_atualizacao)"
                + " VALUES (?, 'Sabor', 1, 2, 'MAIOR', 0, NOW(6), NOW(6))", produto);
        long grupo = jdbc.queryForObject("SELECT MAX(id) FROM grupo_opcao", Long.class);
        for (int preco : new int[] {5, 8}) {
            jdbc.update("INSERT INTO opcao_produto (grupo_opcao_id, nome, preco, ativa, ordem, data_criacao, data_atualizacao)"
                    + " VALUES (?, 'S', ?, TRUE, 0, NOW(6), NOW(6))", grupo, preco);
        }
        long maior = jdbc.queryForObject("SELECT MAX(id) FROM opcao_produto", Long.class);
        String token = texto(mvc.perform(post("/api/v1/carrinhos").contentType(MediaType.APPLICATION_JSON)
                .content("{\"lojaId\":" + lojaId + "}")).andReturn().getResponse().getContentAsString(), "token");
        mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":1}")).andExpect(status().isUnprocessableEntity());
        String item = mvc.perform(post("/api/v1/carrinhos/" + token + "/itens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"varianteProdutoLojaId\":" + varianteId + ",\"quantidade\":1,\"opcoes\":[" + (maior - 1) + "," + maior + "]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(item).contains("\"precoUnitario\":108").contains("\"grupo\":\"Sabor\"");
        jdbc.update("INSERT INTO funcionamento_loja (loja_id, fechada_agora, data_criacao, data_atualizacao) VALUES (?, TRUE, NOW(6), NOW(6))", lojaId);
        mvc.perform(post("/api/v1/carrinhos/" + token + "/finalizar-compra").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nome\":\"Comprador\",\"email\":\"f@x.com\",\"formaPagamento\":\"PIX\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void pixTemBrCodeValidoQrExpiracaoEPagaPeloWebhook() throws Exception {
        String[] p = pedido(2, "PIX", "pix@x.com");
        String r1 = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").header("Idempotency-Key", "k-1"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(r1).contains("\"situacao\":\"PENDENTE\"").contains("\"expiraEm\":\"").contains("<svg");
        String copia = texto(r1, "copiaECola");
        assertThat(PixBrCode.crcValido(copia)).isTrue();
        assertThat(copia).contains("br.gov.bcb.pix").contains("5406200.00");

        String r2 = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").header("Idempotency-Key", "k-1"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(texto(r2, "referenciaExterna")).isEqualTo(texto(r1, "referenciaExterna"));

        byte[] png = mvc.perform(get("/api/v1/carrinhos/" + p[0] + "/pagamento/qrcode.png")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(png).startsWith(new byte[] {(byte) 0x89, 'P', 'N', 'G'});

        assertThat(mvc.perform(get("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString())
                .contains("\"situacao\":\"PENDENTE\"").contains("\"situacaoPedido\":\"AGUARDANDO_PAGAMENTO\"");

        String ref = texto(r1, "referenciaExterna");
        String ruim = "{\"referencia\":\"" + ref + "\",\"status\":\"APROVADO\"}";
        assertThat(webhook(ruim, "00ff")).isEqualTo(401);
        assertThat(pedidoSituacao(p[1])).isEqualTo("AGUARDANDO_PAGAMENTO");
        assertThat(aprovarPorWebhook(ref)).isEqualTo(200);
        assertThat(aprovarPorWebhook(ref)).as("repetido").isEqualTo(200);
        assertThat(pedidoSituacao(p[1])).isEqualTo("PAGO");
        assertThat(jdbc.queryForObject("SELECT estoque_quantidade FROM variante_produto_loja WHERE id = ?", Integer.class, varianteId)).isEqualTo(48);

        assertThat(jdbc.queryForList("SELECT situacao FROM webhook_pagamento WHERE referencia_externa = ? OR referencia_externa IS NULL ORDER BY id",
                String.class, ref)).contains("PROCESSADO").doesNotContain("REJEITADO"); // assinatura inválida não grava nada
    }

    @Test
    void pixExpiradoPagoDepoisAindaEAceito() throws Exception {
        String[] p = pedido(1, "PIX", "exp@x.com");
        String ref = texto(mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString(),
                "referenciaExterna");
        jdbc.update("UPDATE pagamento_pedido SET expira_em = DATE_SUB(NOW(6), INTERVAL 1 MINUTE) WHERE referencia_externa = ?", ref);
        assertThat(expiracao.expirarVencidos()).isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT situacao FROM pagamento_pedido WHERE referencia_externa = ?", String.class, ref)).isEqualTo("EXPIRADO");

        // comprador gera um novo PIX; o antigo ainda pago pelo banco concilia
        String novo = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString();
        assertThat(texto(novo, "referenciaExterna")).isNotEqualTo(ref);
        assertThat(aprovarPorWebhook(ref)).isEqualTo(200);
        assertThat(pedidoSituacao(p[1])).isEqualTo("PAGO");
    }

    @Test
    void cartaoParceladoComJurosAprovaNaHoraEPagaOPedido() throws Exception {
        String[] p = pedido(10, "CARTAO_CREDITO", "cartao@x.com"); // R$ 1.000,00
        String opcoes = mvc.perform(get("/api/v1/carrinhos/" + p[0] + "/pagamento/parcelamento")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(opcoes).contains("\"parcelas\":12").contains("\"semJuros\":true").contains("\"semJuros\":false");

        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON).content("{\"parcelas\":6}"))
                .andExpect(status().isUnprocessableEntity()); // sem token
        String tok = token("4111 1111 1111 1111");
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartaoToken\":\"" + tok + "\",\"parcelas\":99}")).andExpect(status().isBadRequest());
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartaoToken\":\"" + tok + "\",\"parcelas\":6}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(r).contains("\"situacao\":\"APROVADO\"").contains("\"bandeira\":\"VISA\"").contains("\"finalCartao\":\"1111\"")
                .contains("\"parcelas\":6").contains("\"situacaoPedido\":\"PAGO\"");
        assertThat(jdbc.queryForObject("SELECT valor FROM pagamento_pedido WHERE pedido_id = ?", java.math.BigDecimal.class, Long.parseLong(p[1])))
                .isGreaterThan(new java.math.BigDecimal("1000.00"));
        assertThat(pedidoSituacao(p[1])).isEqualTo("PAGO");
        // os juros entram no valor_total do pedido (= valor cobrado) e ficam registrados à parte em valor_juros
        var pedidoRow = jdbc.queryForMap("SELECT valor_total, valor_juros FROM pedido WHERE id = ?", Long.parseLong(p[1]));
        var cobrado = jdbc.queryForObject("SELECT valor FROM pagamento_pedido WHERE pedido_id = ?", java.math.BigDecimal.class, Long.parseLong(p[1]));
        assertThat(((java.math.BigDecimal) pedidoRow.get("valor_total")).compareTo(cobrado)).isZero();
        assertThat(((java.math.BigDecimal) pedidoRow.get("valor_juros")).signum()).isPositive();
        assertThat(((java.math.BigDecimal) pedidoRow.get("valor_total")).subtract((java.math.BigDecimal) pedidoRow.get("valor_juros")))
                .isEqualByComparingTo("1000.00");
    }

    @Test
    void trocarParaPixDepoisDeCartaoRecusadoTiraOsJurosDoPedido() throws Exception {
        String[] p = pedido(10, "CARTAO_CREDITO", "juros@x.com"); // R$ 1.000,00
        String ruim = token("4000000000000002");
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartaoToken\":\"" + ruim + "\",\"parcelas\":6}")).andExpect(status().isCreated());
        assertThat(jdbc.queryForObject("SELECT valor_juros FROM pedido WHERE id = ?", java.math.BigDecimal.class, Long.parseLong(p[1])).signum())
                .isPositive();
        // o parcelamento continua calculado sobre o total sem juros (não compõe a cada tentativa)
        String opcoes = mvc.perform(get("/api/v1/carrinhos/" + p[0] + "/pagamento/parcelamento")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(opcoes).contains("\"totalPedido\":1000");
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"formaPagamento\":\"PIX\"}")).andExpect(status().isCreated());
        var row = jdbc.queryForMap("SELECT valor_total, valor_juros FROM pedido WHERE id = ?", Long.parseLong(p[1]));
        assertThat((java.math.BigDecimal) row.get("valor_juros")).isEqualByComparingTo("0");
        assertThat((java.math.BigDecimal) row.get("valor_total")).isEqualByComparingTo("1000.00");
    }

    @Test
    void cartaoRecusadoPeloEmissorDeixaTentarDeNovoENaoPagaOPedido() throws Exception {
        String[] p = pedido(1, "CARTAO_CREDITO", "recusa@x.com");
        String ruim = token("4000000000000002");
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartaoToken\":\"" + ruim + "\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(r).contains("\"situacao\":\"RECUSADO\"").contains("Cartão recusado pelo emissor");
        assertThat(pedidoSituacao(p[1])).isEqualTo("AGUARDANDO_PAGAMENTO");
        String bom = token("5555555555554444");
        String r2 = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartaoToken\":\"" + bom + "\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(r2).contains("\"situacao\":\"APROVADO\"").contains("MASTERCARD");
        assertThat(pedidoSituacao(p[1])).isEqualTo("PAGO");
    }

    @Test
    void tokenizacaoRejeitaCartaoInvalido() throws Exception {
        mvc.perform(post("/api/v1/pagamentos/cartao/tokens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"numero\":\"4111111111111112\",\"titular\":\"X Y\",\"validadeMes\":12,\"validadeAno\":2032,\"cvv\":\"123\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/pagamentos/cartao/tokens").contentType(MediaType.APPLICATION_JSON)
                .content("{\"numero\":\"4111111111111111\",\"titular\":\"X Y\",\"validadeMes\":1,\"validadeAno\":2020,\"cvv\":\"123\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void valorAltoVaiParaAnaliseEOLojistaDecide() throws Exception {
        String[] p = pedido(40, "CARTAO_CREDITO", "alto@x.com"); // R$ 4.000,00 > limite de análise (3.000)
        String tok = token("4111111111111111");
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartaoToken\":\"" + tok + "\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(r).contains("\"situacao\":\"EM_ANALISE\"");
        assertThat(pedidoSituacao(p[1])).isEqualTo("AGUARDANDO_PAGAMENTO");
        long id = numero(r, "id");
        mvc.perform(post("/api/v1/pagamentos/" + id + "/analise").contentType(MediaType.APPLICATION_JSON).content("{\"aprovar\":true}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/pagamentos/" + id + "/analise").with(jwt().authorities(() -> "LOJA_GERENCIAR"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"aprovar\":true}")).andExpect(status().isOk());
        assertThat(pedidoSituacao(p[1])).isEqualTo("PAGO");
    }

    @Test
    void boletoTemLinhaDigitavelValidaEVencimento() throws Exception {
        String[] p = pedido(1, "BOLETO", "boleto@x.com");
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String linha = texto(r, "linhaDigitavel");
        assertThat(BoletoBancario.linhaDigitavelValida(linha)).isTrue();
        assertThat(texto(r, "codigoBarras")).hasSize(44);
        assertThat(r).contains("\"vencimento\":\"");
    }

    @Test
    void reembolsoParcialETotalPeloLojista() throws Exception {
        String[] p = pedido(2, "PIX", "reemb@x.com");
        String ref = texto(mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString(),
                "referenciaExterna");
        aprovarPorWebhook(ref);
        long id = jdbc.queryForObject("SELECT id FROM pagamento_pedido WHERE referencia_externa = ?", Long.class, ref);
        var gerenciar = jwt().authorities(() -> "LOJA_GERENCIAR");
        mvc.perform(post("/api/v1/pagamentos/" + id + "/reembolso").with(gerenciar).contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":50.00}")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT valor_reembolsado FROM pagamento_pedido WHERE id = ?", java.math.BigDecimal.class, id))
                .isEqualByComparingTo("50.00");
        mvc.perform(post("/api/v1/pagamentos/" + id + "/reembolso").with(gerenciar).contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":500.00}")).andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/api/v1/pagamentos/" + id + "/reembolso").with(gerenciar)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT situacao FROM pagamento_pedido WHERE id = ?", String.class, id)).isEqualTo("REEMBOLSADO");
        assertThat(jdbc.queryForObject("SELECT valor_reembolsado FROM pagamento_pedido WHERE id = ?", java.math.BigDecimal.class, id))
                .isEqualByComparingTo("200.00");
    }

    @Test
    void reembolsoRepetidoComOMesmoSaldoVistoNaoDevolveDuasVezes() throws Exception {
        String[] p = pedido(2, "PIX", "duplo@x.com");
        String ref = texto(mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andReturn().getResponse().getContentAsString(),
                "referenciaExterna");
        aprovarPorWebhook(ref);
        long id = jdbc.queryForObject("SELECT id FROM pagamento_pedido WHERE referencia_externa = ?", Long.class, ref);
        var reembolso = post("/api/v1/pagamentos/" + id + "/reembolso").with(jwt().authorities(() -> "LOJA_GERENCIAR"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":50.00,\"jaReembolsado\":0}");

        mvc.perform(reembolso).andExpect(status().isOk());
        mvc.perform(reembolso).andExpect(status().isConflict());

        assertThat(jdbc.queryForObject("SELECT valor_reembolsado FROM pagamento_pedido WHERE id = ?", java.math.BigDecimal.class, id))
                .isEqualByComparingTo("50.00");
    }

    @Test
    void pedidoComBoletoNaValidadeNaoExpiraEVencidoLiberaAReserva() throws Exception {
        String[] p = pedido(1, "BOLETO", "boletottl@x.com");
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated());

        expiracaoPedido.expirarCriadosAntesDe(java.time.Instant.now().plusSeconds(60));
        assertThat(pedidoSituacao(p[1])).isEqualTo("AGUARDANDO_PAGAMENTO");

        jdbc.update("UPDATE pagamento_pedido SET expira_em = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 2 DAY) WHERE pedido_id = ?",
                Long.parseLong(p[1]));
        expiracaoPedido.expirarCriadosAntesDe(java.time.Instant.now().plusSeconds(60));
        assertThat(pedidoSituacao(p[1])).isEqualTo("CANCELADO");
        assertThat(jdbc.queryForObject("SELECT estoque_reservado FROM variante_produto_loja WHERE id = ?", java.math.BigDecimal.class,
                varianteId)).isEqualByComparingTo("0");
    }

    @Test
    void trocaDeFormaCancelaOPixEmAbertoECobraNoCartao() throws Exception {
        String[] p = pedido(1, "PIX", "troca@x.com");
        mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento")).andExpect(status().isCreated());
        String tok = token("4111111111111111");
        String r = mvc.perform(post("/api/v1/carrinhos/" + p[0] + "/pagamento").contentType(MediaType.APPLICATION_JSON)
                .content("{\"formaPagamento\":\"CARTAO_CREDITO\",\"cartaoToken\":\"" + tok + "\"}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(r).contains("\"situacao\":\"APROVADO\"");
        assertThat(jdbc.queryForList("SELECT situacao FROM pagamento_pedido WHERE pedido_id = ? ORDER BY id", String.class, Long.parseLong(p[1])))
                .containsExactly("CANCELADO", "APROVADO");
    }
}
