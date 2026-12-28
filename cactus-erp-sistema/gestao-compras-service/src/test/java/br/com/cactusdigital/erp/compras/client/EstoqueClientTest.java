package br.com.cactusdigital.erp.compras.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class EstoqueClientTest {

    @Test
    void depositoInexistenteNaoEFalhaDeIntegracao() {
        var builder = RestClient.builder().baseUrl("http://estoque");
        var servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("http://estoque/api/v1/depositos/99")).andRespond(withResourceNotFound());

        assertThat(new EstoqueClient(builder.build()).buscarDeposito(99L)).isNull();
    }
}
