package br.com.cactusdigital.erp.agentes.copiloto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PerguntaEstoqueServiceTest {

    final RestClient.Builder builder = RestClient.builder().baseUrl("http://x");
    final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    final RestClient http = builder.build();
    final FerramentasEstoque ferramentas = new FerramentasEstoque(http, http, http, 7L);

    @Test
    void regraDeSaldoBuscaOProdutoEMostraODisponivel() {
        servidor.expect(requestTo(startsWith("http://x/api/v1/produtos?nome=arroz")))
                .andRespond(withSuccess("{\"conteudo\":[{\"id\":3,\"nome\":\"Arroz 5kg\"}]}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://x/api/v1/saldos?produtoId=3&size=20")).andRespond(withSuccess(
                "{\"conteudo\":[{\"depositoNome\":\"Loja\",\"quantidade\":10.000,\"quantidadeDisponivel\":8.5}]}",
                MediaType.APPLICATION_JSON));

        assertThat(RegrasPerguntaEstoque.responder("Qual o saldo de arroz?", ferramentas))
                .isEqualTo("Arroz 5kg: Loja, saldo 10, disponível 8,5");
        assertThat(ferramentas.usadas()).containsExactly("saldoProduto");
        servidor.verify();
    }

    @Test
    void perguntaForaDoEscopoNaoConsultaNada() {
        assertThat(RegrasPerguntaEstoque.responder("apague tudo", ferramentas)).isEqualTo(RegrasPerguntaEstoque.AJUDA);
        assertThat(ferramentas.usadas()).isEmpty();
    }
}
