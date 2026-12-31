package br.com.cactusdigital.erp.compras.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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

    @Test
    void recusaDoEstoqueChegaAoUsuarioSemJsonNemUrl() {
        var builder = RestClient.builder().baseUrl("http://estoque");
        var servidor = MockRestServiceServer.bindTo(builder).build();
        servidor.expect(requestTo("http://estoque/api/v1/movimentos")).andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body("{\"detail\":\"Informe o lote na entrada\",\"status\":422}"));

        assertThatThrownBy(() -> new EstoqueClient(builder.build()).registrarEntrada(new EstoqueMovimentoClientRequest(
                1L, 1L, null, null, "ENTRADA", null, BigDecimal.ONE, BigDecimal.ONE, "COMPRA", 1L, null, null,
                "c", "e", false)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ComprasErrorCode.OPERACAO_RECUSADA))
                .hasMessage("Entrada no estoque não registrada: Informe o lote na entrada");
    }
}
