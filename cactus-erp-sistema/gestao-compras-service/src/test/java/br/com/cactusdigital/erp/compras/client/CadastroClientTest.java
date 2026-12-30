package br.com.cactusdigital.erp.compras.client;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class CadastroClientTest {

    @Test
    void produtoExcluidoEDiferenteDeCadastroForaDoAr() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/1")).andRespond(withResourceNotFound());
        servidor.expect(requestTo("http://cadastro/api/v1/produtos/2")).andRespond(withServerError());
        CadastroClient client = new CadastroClient(builder.build());

        assertThatThrownBy(() -> client.buscarProduto(1L)).isInstanceOfSatisfying(BusinessException.class,
                ex -> org.assertj.core.api.Assertions.assertThat(ex.getErrorCode())
                        .isEqualTo(ComprasErrorCode.PRODUTO_INEXISTENTE));
        assertThatThrownBy(() -> client.buscarProduto(2L)).isInstanceOfSatisfying(BusinessException.class,
                ex -> org.assertj.core.api.Assertions.assertThat(ex.getErrorCode())
                        .isEqualTo(ComprasErrorCode.FALHA_INTEGRACAO_CADASTRO));
    }
}
