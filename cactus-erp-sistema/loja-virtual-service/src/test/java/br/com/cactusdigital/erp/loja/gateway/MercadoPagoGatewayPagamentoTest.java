package br.com.cactusdigital.erp.loja.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.ObjectMapper;

/** Testes do adaptador contra um servidor simulado — NÃO valida contra o sandbox real do Mercado Pago. */
class MercadoPagoGatewayPagamentoTest {

    private static final String BASE = "https://api.mercadopago.test";
    private static final String SEGREDO = "segredo-de-teste";

    private MockRestServiceServer server;
    private MercadoPagoGatewayPagamento gateway;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        gateway = new MercadoPagoGatewayPagamento(builder, new ObjectMapper(), "TOKEN-FAKE", SEGREDO, BASE,
                "https://loja.test/hook", "comprador@teste.com");
    }

    @Test
    void criaCobrancaPix() {
        server.expect(requestTo(BASE + "/v1/payments"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer TOKEN-FAKE"))
                .andExpect(header("X-Idempotency-Key", org.hamcrest.Matchers.not(org.hamcrest.Matchers.emptyOrNullString())))
                .andExpect(jsonPath("$.payment_method_id").value("pix"))
                .andExpect(jsonPath("$.transaction_amount").value(150.5))
                .andExpect(jsonPath("$.external_reference").value("42"))
                .andExpect(jsonPath("$.notification_url").value("https://loja.test/hook"))
                .andRespond(withSuccess("""
                        {"id":123456789,"status":"pending","point_of_interaction":{"transaction_data":{"qr_code":"000201PIXCOPIAECOLA"}}}
                        """, MediaType.APPLICATION_JSON));

        var cobranca = gateway.criarCobranca(42L, FormaPagamentoLoja.PIX, new BigDecimal("150.5"));

        assertThat(cobranca.referenciaExterna()).isEqualTo("123456789");
        assertThat(cobranca.codigoPagamento()).isEqualTo("000201PIXCOPIAECOLA");
        server.verify();
    }

    @Test
    void pixLevaOVencimentoParaOMercadoPago() {
        server.expect(requestTo(BASE + "/v1/payments"))
                .andExpect(jsonPath("$.date_of_expiration").value("2099-03-10T12:00:00.000-03:00"))
                .andRespond(withSuccess("{\"id\":1,\"point_of_interaction\":{\"transaction_data\":{\"qr_code\":\"X\"}}}",
                        MediaType.APPLICATION_JSON));

        gateway.cobrar(new SolicitacaoCobranca(42L, FormaPagamentoLoja.PIX, BigDecimal.TEN, 1, null, null, null,
                java.time.Instant.parse("2099-03-10T15:00:00Z"), "Loja", "c@teste.com"));

        server.verify();
    }

    @Test
    void cartaoNaoSuportado() {
        assertThatThrownBy(() -> gateway.criarCobranca(1L, FormaPagamentoLoja.CARTAO_CREDITO, BigDecimal.TEN))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void reembolsaPagamento() {
        server.expect(requestTo(BASE + "/v1/payments/123/refunds"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Idempotency-Key", "refund-123-10.00"))
                .andExpect(jsonPath("$.amount").value(10.0))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body("{\"id\":9}"));

        gateway.reembolsar("123", new BigDecimal("10"));

        server.verify();
    }

    @Test
    void reembolsoRecusadoPropagaExcecao() {
        server.expect(requestTo(BASE + "/v1/payments/123/refunds")).andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> gateway.reembolsar("123", BigDecimal.ONE))
                .isInstanceOf(RestClientResponseException.class);
    }

    @Test
    void interpretaStatusConsultandoOPagamento() {
        assertThat(interpretarComStatus("approved"))
                .isEqualTo(new GatewayPagamento.EventoPagamento("555", GatewayPagamento.Resultado.APROVADO));
        assertThat(interpretarComStatus("rejected").resultado()).isEqualTo(GatewayPagamento.Resultado.RECUSADO);
        assertThat(interpretarComStatus("cancelled").resultado()).isEqualTo(GatewayPagamento.Resultado.RECUSADO);
        assertThat(interpretarComStatus("pending")).isNull();
        assertThat(interpretarComStatus("in_process")).isNull();
    }

    private GatewayPagamento.EventoPagamento interpretarComStatus(String status) {
        server.reset();
        server.expect(requestTo(BASE + "/v1/payments/555")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"id\":555,\"status\":\"" + status + "\"}", MediaType.APPLICATION_JSON));
        var req = new WebhookRequest("{\"type\":\"payment\",\"data\":{\"id\":\"555\"}}", Map.of(), Map.of("data.id", "555"));
        var evento = gateway.interpretar(req);
        server.verify();
        return evento;
    }

    @Test
    void ignoraEventoQueNaoEPagamento() {
        var req = new WebhookRequest("{\"type\":\"merchant_order\",\"data\":{\"id\":\"1\"}}", Map.of(), Map.of("data.id", "1"));
        assertThat(gateway.interpretar(req)).isNull();
        server.verify();
    }

    @Test
    void assinaturaValida() {
        assertThat(gateway.assinaturaValida(
                webhook("1700000000", assinar("id:555;request-id:req-1;ts:1700000000;"), "req-1"))).isTrue();
    }

    @Test
    void assinaturaInvalida() {
        assertThat(gateway.assinaturaValida(webhook("1700000000", "deadbeef", "req-1"))).isFalse();
        // assinatura calculada para outro request-id
        assertThat(gateway.assinaturaValida(
                webhook("1700000000", assinar("id:555;request-id:outro;ts:1700000000;"), "req-1"))).isFalse();
    }

    @Test
    void assinaturaSemTimestampOuSemCabecalho() {
        var semTs = new WebhookRequest("{}", Map.of("x-signature", "v1=" + assinar("id:555;request-id:req-1;ts:;"),
                "x-request-id", "req-1"), Map.of("data.id", "555"));
        assertThat(gateway.assinaturaValida(semTs)).isFalse();
        assertThat(gateway.assinaturaValida(new WebhookRequest("{}", Map.of(), Map.of("data.id", "555")))).isFalse();
    }

    @Test
    void semSegredoConfiguradoRecusaTudo() {
        var semSegredo = new MercadoPagoGatewayPagamento(RestClient.builder(), new ObjectMapper(), "t", "", BASE, "", "e@e.com");
        assertThat(semSegredo.assinaturaValida(webhook("1", assinar("id:555;request-id:req-1;ts:1;"), "req-1"))).isFalse();
    }

    private WebhookRequest webhook(String ts, String v1, String requestId) {
        return new WebhookRequest("{}", Map.of("X-Signature", "ts=" + ts + ",v1=" + v1, "X-Request-Id", requestId),
                Map.of("data.id", "555"));
    }

    private String assinar(String manifest) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SEGREDO.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
