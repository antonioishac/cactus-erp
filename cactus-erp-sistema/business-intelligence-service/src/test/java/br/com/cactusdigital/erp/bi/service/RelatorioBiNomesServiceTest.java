package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.client.response.MockRestResponseCreators;
import org.springframework.web.client.RestClient;

class RelatorioBiNomesServiceTest {

    @Test
    void resolveEmpresaNoCadastroEDepositoNoEstoque() {
        RestClient.Builder cadastro = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer sCadastro = MockRestServiceServer.bindTo(cadastro).build();
        sCadastro.expect(MockRestRequestMatchers.requestTo(org.hamcrest.Matchers.containsString("/api/v1/empresas/nomes")))
                .andRespond(MockRestResponseCreators.withSuccess("{\"1\":\"Matriz\"}", MediaType.APPLICATION_JSON));
        RestClient.Builder estoque = RestClient.builder().baseUrl("http://estoque");
        MockRestServiceServer sEstoque = MockRestServiceServer.bindTo(estoque).build();
        sEstoque.expect(MockRestRequestMatchers.requestTo(org.hamcrest.Matchers.containsString("/api/v1/depositos/nomes")))
                .andRespond(MockRestResponseCreators.withSuccess("{\"2\":\"Deposito Central\"}", MediaType.APPLICATION_JSON));

        RelatorioBiNomesService service = new RelatorioBiNomesService(cadastro.build(), estoque.build());

        assertThat(service.nomeEmpresa(1L)).isEqualTo("Matriz");
        assertThat(service.nomeDeposito(2L)).isEqualTo("Deposito Central");
        assertThat(service.nomeEmpresa(null)).isEqualTo("Todas");
        assertThat(service.nomeDeposito(null)).isEqualTo("Todos");
    }

    @Test
    void fallbackParaIdQuandoLookupFalha() {
        RestClient.Builder cadastro = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer.bindTo(cadastro).build()
                .expect(MockRestRequestMatchers.method(HttpMethod.GET)).andRespond(MockRestResponseCreators.withServerError());
        RestClient.Builder estoque = RestClient.builder().baseUrl("http://estoque");
        MockRestServiceServer.bindTo(estoque).build()
                .expect(MockRestRequestMatchers.method(HttpMethod.GET)).andRespond(MockRestResponseCreators.withServerError());

        RelatorioBiNomesService service = new RelatorioBiNomesService(cadastro.build(), estoque.build());

        assertThat(service.nomeEmpresa(1L)).isEqualTo("#1");
        assertThat(service.nomeDeposito(2L)).isEqualTo("#2");
    }
}
