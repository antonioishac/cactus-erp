package br.com.cactusdigital.erp.os.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.os.dto.OsAberturaResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.client.response.MockRestResponseCreators;
import org.springframework.web.client.RestClient;

class RelatorioOsNomesServiceTest {

    private static OsAberturaResponse linha(Long clienteId) {
        return new OsAberturaResponse(1L, 1L, "Aberta", 1L, clienteId, 2L, "1", LocalDate.now(), null, null, null, null, null, null, null, null, null, false, null, BigDecimal.TEN, List.of(), List.of(), List.of());
    }

    @Test
    void resolveNomeDoCliente() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        server.expect(MockRestRequestMatchers.method(HttpMethod.GET))
                .andRespond(MockRestResponseCreators.withSuccess("{\"7\":\"Maria Silva\"}", MediaType.APPLICATION_JSON));

        List<Map<String, Object>> linhas = new RelatorioOsNomesService(b.build()).osPorPeriodo(List.of(linha(7L)));

        assertThat(linhas.get(0)).containsEntry("clienteNome", "Maria Silva");
    }

    @Test
    void fallbackParaIdQuandoLookupFalha() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        server.expect(MockRestRequestMatchers.method(HttpMethod.GET)).andRespond(MockRestResponseCreators.withServerError());

        List<Map<String, Object>> linhas = new RelatorioOsNomesService(b.build()).osPorPeriodo(List.of(linha(7L)));

        assertThat(linhas.get(0)).containsEntry("clienteNome", "#7");
    }
}
