package br.com.cactusdigital.erp.agentes.imagem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoCadastro;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class OpenFoodFactsFonteTest {

    private MockRestServiceServer servidor;
    private OpenFoodFactsFonte fonte;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://off");
        servidor = MockRestServiceServer.bindTo(builder).build();
        fonte = new OpenFoodFactsFonte(builder.build());
    }

    private static ProdutoCadastro produto(String gtin) {
        return new ProdutoCadastro(1L, "Refrigerante Cola 2L", "REFRI COLA", gtin, "RC", "Cactus", "UN", null, null);
    }

    @Test
    void achaPorGtinValidoEMarcaComoConferidaPorGtin() {
        servidor.expect(requestTo("http://off/api/v2/product/7891000100103.json?fields=code,product_name,brands,image_front_url"))
                .andRespond(withSuccess("""
                        {"status":1,"product":{"code":"7891000100103","product_name":"Cola","brands":"Cactus","image_front_url":"https://img/x.jpg"}}
                        """, MediaType.APPLICATION_JSON));

        var lista = fonte.buscar(produto("7891000100103"));

        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).porGtin()).isTrue();
        assertThat(lista.get(0).licenca()).contains("CC-BY-SA");
        assertThat(lista.get(0).urlImagem()).isEqualTo("https://img/x.jpg");
        servidor.verify();
    }

    @Test
    void gtinDesconhecidoRespondeu404MasABuscaPorNomeAindaAcontece() {
        servidor.expect(requestTo("http://off/api/v2/product/7891000100103.json?fields=code,product_name,brands,image_front_url"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON).body("{\"status\":0}"));
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith("http://off/cgi/search.pl?search_terms=")))
                .andRespond(withSuccess("""
                        {"products":[{"code":"1","product_name":"Cola 2L","brands":"Outra","image_front_url":"https://img/y.jpg"},
                                     {"code":"2","product_name":"Sem foto","brands":"X"}]}
                        """, MediaType.APPLICATION_JSON));

        var lista = fonte.buscar(produto("7891000100103"));

        assertThat(lista).hasSize(1);
        assertThat(lista.get(0).porGtin()).isFalse();
        servidor.verify();
    }

    @Test
    void gtinInvalidoNaoVaiParaFonteExternaMasPesquisaPorNome() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith("http://off/cgi/search.pl")))
                .andRespond(withSuccess("{\"products\":[]}", MediaType.APPLICATION_JSON));

        assertThat(fonte.buscar(produto("7890000000025"))).isEmpty();
        servidor.verify();
    }

    @Test
    void foraDoArNaoEstouraEDevolveVazio() {
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith("http://off/api/v2/product/")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        servidor.expect(requestTo(org.hamcrest.Matchers.startsWith("http://off/cgi/search.pl")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(fonte.buscar(produto("7891000100103"))).isEmpty();
    }
}
