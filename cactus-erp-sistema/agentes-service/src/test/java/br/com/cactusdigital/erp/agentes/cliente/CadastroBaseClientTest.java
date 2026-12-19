package br.com.cactusdigital.erp.agentes.cliente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** O contrato HTTP com o cadastro-base (nos testes de integração o cliente é falso, então ele é conferido aqui). */
class CadastroBaseClientTest {

    private MockRestServiceServer servidor;
    private CadastroBaseClient cliente;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://cadastro");
        servidor = MockRestServiceServer.bindTo(builder).build();
        cliente = new CadastroBaseClient(builder.build());
    }

    @Test
    void listaProdutosSemImagemIgnorandoCamposDesconhecidos() {
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/sem-imagem?page=0&size=50&sort=id,asc"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"conteudo":[{"id":11,"nome":"Cola 2L","gtin":"7891000100103","campoNovo":"x","produtoMarcaNome":"Cactus"}],
                         "paginaAtual":0,"tamanhoPagina":50,"totalRegistros":1,"totalPaginas":1,"primeiraPagina":true,"ultimaPagina":true}
                        """, MediaType.APPLICATION_JSON));

        var pagina = cliente.produtosSemImagem(0, 50);

        assertThat(pagina.conteudo()).hasSize(1);
        assertThat(pagina.conteudo().get(0).id()).isEqualTo(11L);
        assertThat(pagina.conteudo().get(0).produtoMarcaNome()).isEqualTo("Cactus");
        servidor.verify();
    }

    @Test
    void enviaAFotoComoMultipartEDevolveAUrl() {
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/imagens/upload"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Content-Type", org.hamcrest.Matchers.startsWith("multipart/form-data")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"arquivo\"")))
                .andRespond(withSuccess("{\"url\":\"http://cadastro/api/v1/imagens-produto/abc.jpg\"}", MediaType.APPLICATION_JSON));

        assertThat(cliente.enviarFoto(new byte[] {1, 2, 3})).isEqualTo("http://cadastro/api/v1/imagens-produto/abc.jpg");
        servidor.verify();
    }

    @Test
    void respostaDoUploadSemUrlEErro() {
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/imagens/upload")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> cliente.enviarFoto(new byte[] {1})).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anexaAFotoPrincipalNaGaleriaDoProduto() {
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/11/imagens"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.url").value("http://cadastro/api/v1/imagens-produto/abc.jpg"))
                .andExpect(jsonPath("$.hashArquivo").value("h1"))
                .andExpect(jsonPath("$.principal").value(true))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        cliente.anexarImagem(11L, "http://cadastro/api/v1/imagens-produto/abc.jpg", "h1");
        servidor.verify();
    }

    @Test
    void removeAFotoPelaUrlCodificada() {
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/11/imagens?url=http://cadastro/api/v1/imagens-produto/abc.jpg"))
                .andExpect(method(HttpMethod.DELETE))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        cliente.removerImagem(11L, "http://cadastro/api/v1/imagens-produto/abc.jpg");
        servidor.verify();
    }
}
