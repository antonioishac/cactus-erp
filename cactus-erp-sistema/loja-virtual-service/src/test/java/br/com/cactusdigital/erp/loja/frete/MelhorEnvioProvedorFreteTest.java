package br.com.cactusdigital.erp.loja.frete;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.frete.ProvedorFrete.OpcaoFrete;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Testes contra mock da API do Melhor Envio (sem acesso à API real). */
class MelhorEnvioProvedorFreteTest {

    private static final String URL = "https://sandbox.melhorenvio.com.br/api/v2/me/shipment/calculate";

    private MockRestServiceServer server;
    private MelhorEnvioProvedorFrete provedor;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        provedor = new MelhorEnvioProvedorFrete(builder, "https://sandbox.melhorenvio.com.br", "tok-teste",
                "01001-000", "CactusERP-Teste", 3, 0);
    }

    @Test
    void mapeiaServicosEEnviaRequisicaoCorreta() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer tok-teste"))
                .andExpect(header("User-Agent", "CactusERP-Teste"))
                .andExpect(jsonPath("$.from.postal_code").value("01001000"))
                .andExpect(jsonPath("$.to.postal_code").value("30130010"))
                .andExpect(jsonPath("$.products[0].weight").value(1.5))
                .andExpect(jsonPath("$.products[0].height").value(10))
                .andExpect(jsonPath("$.products[0].width").value(15))
                .andExpect(jsonPath("$.products[0].length").value(20))
                .andExpect(jsonPath("$.products[0].insurance_value").value(100.0))
                .andExpect(jsonPath("$.options.receipt").value(false))
                .andExpect(jsonPath("$.options.own_hand").value(false))
                .andRespond(withSuccess("""
                        [{"id":1,"name":"PAC","price":"22.50","delivery_time":7,"company":{"name":"Correios"}},
                         {"id":2,"name":"SEDEX","price":"41.90","delivery_time":3,"company":{"name":"Correios"}},
                         {"id":3,"name":".Package","price":"30.00","delivery_time":5,"company":{"name":"Jadlog"}}]
                        """, MediaType.APPLICATION_JSON));

        // CEP formatado com hífen na entrada
        List<OpcaoFrete> opcoes = provedor.cotar("30130-010", new BigDecimal("1.5"), new BigDecimal("100"));

        assertThat(opcoes).hasSize(3);
        assertThat(opcoes.get(0)).isEqualTo(new OpcaoFrete("ME_1", "Correios - PAC", new BigDecimal("22.50"), 7));
        assertThat(opcoes.get(1).servico()).isEqualTo("ME_2");
        assertThat(opcoes.get(2).nome()).isEqualTo("Jadlog - .Package");
        assertThat(provedor.nome()).isEqualTo("MELHOR_ENVIO");
        server.verify();
    }

    @Test
    void ignoraServicoComErro() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                [{"id":1,"name":"PAC","price":"22.50","delivery_time":7,"company":{"name":"Correios"}},
                 {"id":9,"name":"Mini Envios","error":"Serviço indisponível para o trecho","company":{"name":"Correios"}}]
                """, MediaType.APPLICATION_JSON));

        List<OpcaoFrete> opcoes = provedor.cotar("30130010", BigDecimal.ONE, BigDecimal.TEN);

        assertThat(opcoes).extracting(OpcaoFrete::servico).containsExactly("ME_1");
    }

    @Test
    void preferePrecoEPrazoComDesconto() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                [{"id":2,"name":"SEDEX","price":"41.90","custom_price":"35.10","delivery_time":3,
                  "custom_delivery_time":4,"company":{"name":"Correios"}}]
                """, MediaType.APPLICATION_JSON));

        List<OpcaoFrete> opcoes = provedor.cotar("30130010", BigDecimal.ONE, BigDecimal.TEN);

        assertThat(opcoes).containsExactly(new OpcaoFrete("ME_2", "Correios - SEDEX", new BigDecimal("35.10"), 4));
    }

    @Test
    void falha5xxViraBadGatewayLimpoAposTresTentativas() {
        server.expect(ExpectedCount.times(3), requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> provedor.cotar("30130010", BigDecimal.ONE, BigDecimal.TEN))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(LojaVirtualErrorCode.FRETE_PROVEDOR_INDISPONIVEL);
                    assertThat(e.getErrorCode().httpStatusPadrao().value()).isEqualTo(502);
                });
        server.verify();
    }

    @Test
    void tentaDeNovoNaFalhaTransitoriaEResponde() {
        server.expect(requestTo(URL)).andRespond(withServerError());
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                [{"id":1,"name":"PAC","price":"22.50","delivery_time":7,"company":{"name":"Correios"}}]
                """, MediaType.APPLICATION_JSON));

        assertThat(provedor.cotar("30130010", BigDecimal.ONE, BigDecimal.TEN)).extracting(OpcaoFrete::servico).containsExactly("ME_1");
        server.verify();
    }

    @Test
    void erro4xxDeCredencialNaoRepete() {
        server.expect(ExpectedCount.once(), requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> provedor.cotar("30130010", BigDecimal.ONE, BigDecimal.TEN))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(LojaVirtualErrorCode.FRETE_PROVEDOR_INDISPONIVEL));
        server.verify();
    }

    @Test
    void enviaUmProdutoPorVolumeComDimensoesPesoESeguro() {
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.products.length()").value(2))
                .andExpect(jsonPath("$.products[0].id").value("1"))
                .andExpect(jsonPath("$.products[0].length").value(30))
                .andExpect(jsonPath("$.products[0].width").value(20))
                .andExpect(jsonPath("$.products[0].height").value(8))
                .andExpect(jsonPath("$.products[0].weight").value(2.5))
                .andExpect(jsonPath("$.products[0].insurance_value").value(120.0))
                .andExpect(jsonPath("$.products[1].id").value("2"))
                .andExpect(jsonPath("$.products[1].weight").value(31.0))
                .andExpect(jsonPath("$.products[1].quantity").value(1))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        provedor.cotarVolumes("30130010", List.of(
                new VolumeFrete(new BigDecimal("2.5"), 30, 20, 8, new BigDecimal("120")),
                new VolumeFrete(new BigDecimal("31"), 50, 40, 30, new BigDecimal("500"))));

        server.verify();
    }

    @Test
    void respostaIlegivelViraBadGateway() {
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"message\":\"x\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provedor.cotar("30130010", BigDecimal.ONE, BigDecimal.TEN))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(LojaVirtualErrorCode.FRETE_PROVEDOR_INDISPONIVEL));
    }
}
