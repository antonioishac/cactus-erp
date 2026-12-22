package br.com.cactusdigital.erp.agentes.qualidade;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Contrato HTTP com o cadastro: PATCH parcial de qualidade com o token do usuário. */
class CadastroQualidadeHttpTest {

    @Test
    void corrigeOProdutoPeloPatchComOTokenDoUsuario() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        RestClient http = builder.defaultHeader("Authorization", "Bearer tok-usuario").build();
        CadastroQualidadeHttp cliente = new CadastroQualidadeHttp("http://cadastro") {
            @Override RestClient cliente() { return http; }
        };
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/7/qualidade")).andExpect(method(HttpMethod.PATCH))
                .andExpect(header("Authorization", "Bearer tok-usuario"))
                .andExpect(content().json("{\"nome\":\"Café Melitta 500g\",\"ncmId\":null}"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        cliente.corrigir(7L, new CadastroQualidadePorta.Correcao(null, null, "Café Melitta 500g", null, null, null));

        servidor.verify();
    }
}
