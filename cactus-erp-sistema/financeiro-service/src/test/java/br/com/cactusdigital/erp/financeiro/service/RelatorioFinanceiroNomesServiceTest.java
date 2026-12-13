package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.client.response.MockRestResponseCreators;
import org.springframework.web.client.RestClient;
import br.com.cactusdigital.erp.financeiro.dto.TipoTituloRelatorio;
import br.com.cactusdigital.erp.financeiro.dto.TituloEmAbertoResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

class RelatorioFinanceiroNomesServiceTest {

    private static TituloEmAbertoResponse titulo(Long pessoaId) {
        return new TituloEmAbertoResponse(1L, pessoaId, "NF-1", "desc", LocalDate.now(), LocalDate.now(), "ABERTA", 0,
                BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN);
    }

    private static MockRestServiceServer servidor(RestClient.Builder b, String uriContem, String corpo) {
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        server.expect(MockRestRequestMatchers.method(HttpMethod.GET))
                .andExpect(MockRestRequestMatchers.requestTo(org.hamcrest.Matchers.containsString(uriContem)))
                .andRespond(MockRestResponseCreators.withSuccess(corpo, MediaType.APPLICATION_JSON));
        return server;
    }

    @Test
    void receberResolveNomeDoCliente() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        servidor(b, "/api/v1/clientes/nomes", "{\"7\":\"Maria Silva\"}");

        List<Map<String, Object>> linhas = new RelatorioFinanceiroNomesService(b.build())
                .titulosEmAberto(TipoTituloRelatorio.RECEBER, List.of(titulo(7L)));

        assertThat(linhas.get(0)).containsEntry("pessoaNome", "Maria Silva").containsEntry("numeroDocumento", "NF-1");
    }

    @Test
    void pagarResolveNomeDoFornecedor() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        servidor(b, "/api/v1/fornecedores/nomes", "{\"4\":\"Acme Ltda\"}");

        List<Map<String, Object>> linhas = new RelatorioFinanceiroNomesService(b.build())
                .titulosEmAberto(TipoTituloRelatorio.PAGAR, List.of(titulo(4L)));

        assertThat(linhas.get(0)).containsEntry("pessoaNome", "Acme Ltda");
    }

    @Test
    void fallbackParaIdQuandoLookupFalha() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        server.expect(MockRestRequestMatchers.method(HttpMethod.GET)).andRespond(MockRestResponseCreators.withServerError());

        List<Map<String, Object>> linhas = new RelatorioFinanceiroNomesService(b.build())
                .titulosEmAberto(TipoTituloRelatorio.RECEBER, List.of(titulo(7L)));

        assertThat(linhas.get(0)).containsEntry("pessoaNome", "#7");
    }

    @Test
    void cabecalhoResolveEmpresaEPessoa() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        servidor(b, "/api/v1/empresas/nomes", "{\"3\":\"Matriz\"}");
        RelatorioFinanceiroNomesService service = new RelatorioFinanceiroNomesService(b.build());

        assertThat(service.nomeEmpresa(3L)).isEqualTo("Matriz");
        assertThat(service.nomePessoa(TipoTituloRelatorio.RECEBER, null)).isEqualTo("Todos");
    }

    @Test
    void cabecalhoCaiParaIdQuandoLookupFalha() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        server.expect(MockRestRequestMatchers.method(HttpMethod.GET)).andRespond(MockRestResponseCreators.withServerError());

        assertThat(new RelatorioFinanceiroNomesService(b.build()).nomeEmpresa(3L)).isEqualTo("#3");
    }
}
