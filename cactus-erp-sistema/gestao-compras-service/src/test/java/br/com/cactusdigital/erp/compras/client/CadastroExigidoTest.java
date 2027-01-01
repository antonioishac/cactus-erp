package br.com.cactusdigital.erp.compras.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class CadastroExigidoTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://cadastro");
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    private final CadastroClient client = new CadastroClient(builder.build());

    @Test
    void idInexistenteEInativoSaoRecusadosComMensagem() {
        servidor.expect(requestTo("http://cadastro/api/v1/fornecedores/99")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        servidor.expect(requestTo("http://cadastro/api/v1/colaboradores/2")).andRespond(withSuccess(
                "{\"id\":2,\"nome\":\"Ana\",\"situacao\":\"INATIVO\"}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://cadastro/api/v1/colaboradores/3")).andRespond(withSuccess(
                "{\"id\":3,\"nome\":\"Bia\",\"situacao\":\"ATIVO\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.exigirFornecedor(99L)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("Fornecedor #99 não existe");
        assertThatThrownBy(() -> client.exigirColaborador(2L)).hasMessageContaining("Ana está inativo");
        assertThat(client.exigirColaborador(3L).nome()).isEqualTo("Bia");
    }

    @Test
    void semPermissaoNoColaboradorNaoTravaODocumento() {
        servidor.expect(requestTo("http://cadastro/api/v1/colaboradores/4")).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThat(client.exigirColaborador(4L)).isNull();
    }
}
