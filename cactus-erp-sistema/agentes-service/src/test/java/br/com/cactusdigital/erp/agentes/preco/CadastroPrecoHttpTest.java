package br.com.cactusdigital.erp.agentes.preco;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Contrato HTTP com o cadastro: PATCH do preço de venda com o token do usuário. */
class CadastroPrecoHttpTest {

    @Test
    void trocaOPrecoPeloPatchComOTokenDoUsuario() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        RestClient http = builder.defaultHeader("Authorization", "Bearer tok-usuario").build();
        CadastroPrecoHttp cliente = new CadastroPrecoHttp("http://cadastro") {
            @Override RestClient cliente() { return http; }
        };
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/7/preco-venda")).andExpect(method(HttpMethod.PATCH))
                .andExpect(header("Authorization", "Bearer tok-usuario")).andExpect(content().json("{\"valorVenda\":13.90}"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        cliente.atualizarPrecoVenda(7L, new BigDecimal("13.90"));

        servidor.verify();
    }
}
