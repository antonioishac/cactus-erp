package br.com.cactusdigital.erp.producao.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** O estoque pagina com o {@code PageResponse} do common ({@code conteudo}/{@code totalPaginas}). */
class EstoqueMovimentosRestClientTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://estoque");
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    private final EstoqueMovimentosRestClient cliente = new EstoqueMovimentosRestClient(builder.build());

    @Test
    void leOsLotesBaixadosDaPaginaDeMovimentos() {
        servidor.expect(requestTo("http://estoque/api/v1/movimentos?produtoId=1&depositoId=2&sort=id,desc&size=100"))
                .andRespond(withSuccess("""
                        {"conteudo":[{"loteId":9,"quantidade":3,"origemTipo":"ORDEM_PRODUCAO","origemId":5}],"totalPaginas":1}""",
                        MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://estoque/api/v1/lotes/9"))
                .andRespond(withSuccess("{\"id\":9,\"codigo\":\"L1\"}", MediaType.APPLICATION_JSON));

        assertThat(cliente.lotesDaBaixa(1L, 2L, "ORDEM_PRODUCAO", 5L))
                .singleElement()
                .satisfies(l -> {
                    assertThat(l.codigo()).isEqualTo("L1");
                    assertThat(l.quantidade()).isEqualByComparingTo(BigDecimal.valueOf(3));
                });
    }

    @Test
    void reaproveitaLoteExistenteDaSegundaPagina() {
        servidor.expect(requestTo("http://estoque/api/v1/lotes?produtoId=1&page=0&size=200"))
                .andRespond(withSuccess("{\"conteudo\":[],\"totalPaginas\":2}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://estoque/api/v1/lotes?produtoId=1&page=1&size=200"))
                .andRespond(withSuccess("{\"conteudo\":[{\"id\":4,\"codigo\":\"L2\"}],\"totalPaginas\":2}",
                        MediaType.APPLICATION_JSON));

        assertThat(cliente.lote(1L, "l2", null, null)).isEqualTo(4L);
        servidor.verify();
    }
}
