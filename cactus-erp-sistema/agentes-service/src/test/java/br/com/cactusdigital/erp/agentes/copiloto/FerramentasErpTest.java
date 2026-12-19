package br.com.cactusdigital.erp.agentes.copiloto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class FerramentasErpTest {

    MockRestServiceServer servidor;
    FerramentasErp ferramentas;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://bi");
        servidor = MockRestServiceServer.bindTo(builder).build();
        ferramentas = new FerramentasErp(builder.build(), 7L);
    }

    @Test
    void comparativoConsultaSoPorGetComParametrosEEmpresaDoUsuario() {
        servidor.expect(method(HttpMethod.GET))
                .andExpect(requestTo(org.hamcrest.Matchers.startsWith("http://bi/api/v1/indicadores/faturamento/comparativo")))
                .andExpect(queryParam("dataInicio", "2026-12-01"))
                .andExpect(queryParam("empresaId", "7"))
                .andRespond(withSuccess("{\"atual\":{}}", MediaType.APPLICATION_JSON));

        assertThat(ferramentas.faturamentoComparativo("2026-12-01", "2026-12-19", null)).isEqualTo("{\"atual\":{}}");
        assertThat(ferramentas.usadas()).containsExactly("faturamentoComparativo");
        servidor.verify();
    }

    @Test
    void dimensaoInvalidaNaoFazChamadaNenhuma() {
        assertThat(ferramentas.rankingFaturamento("TUDO", "2026-12-01", "2026-12-19", null)).contains("Dimensão inválida");
        servidor.verify();
    }

    @Test
    void semPermissaoOModeloRecebeUmaMensagemClaraEnaoUmaExcecao() {
        servidor.expect(method(HttpMethod.GET)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThat(ferramentas.valorEstoque(null)).contains("não tem permissão");
    }

    @Test
    void resultadoGrandeECortadoParaNaoEstourarOContextoDoModelo() {
        servidor.expect(method(HttpMethod.GET))
                .andRespond(withSuccess("x".repeat(FerramentasErp.LIMITE_RESULTADO + 500), MediaType.APPLICATION_JSON));

        assertThat(ferramentas.comprasPorFornecedor("2026-11")).endsWith("(resultado cortado)");
    }
}
