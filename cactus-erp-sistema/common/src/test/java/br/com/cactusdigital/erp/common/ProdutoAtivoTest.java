package br.com.cactusdigital.erp.common;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.cactusdigital.erp.common.client.ProdutoAtivo;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class ProdutoAtivoTest {

    private static RestClient cadastro(ResponseCreator resposta) {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer.bindTo(builder).build()
                .expect(requestTo("http://cadastro/api/v1/produtos/7")).andRespond(resposta);
        return builder.build();
    }

    private static ResponseCreator produto(String situacao) {
        return withSuccess("{\"id\":7,\"situacao\":\"" + situacao + "\"}", MediaType.APPLICATION_JSON);
    }

    @Test
    void recusaInativoEExcluido() {
        for (ResponseCreator resposta : List.of(produto("INATIVO"), withResourceNotFound())) {
            assertThatThrownBy(() -> ProdutoAtivo.exigir(cadastro(resposta), List.of(7L)))
                    .isInstanceOf(BusinessException.class).hasMessageContaining("7");
        }
    }

    @Test
    void aceitaAtivoENaoBloqueiaSemResposta() {
        for (ResponseCreator resposta : List.of(produto("ATIVO"), withServerError())) {
            assertThatCode(() -> ProdutoAtivo.exigir(cadastro(resposta), List.of(7L))).doesNotThrowAnyException();
        }
    }
}
