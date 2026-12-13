package br.com.cactusdigital.erp.vendas.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.client.response.MockRestResponseCreators;
import org.springframework.web.client.RestClient;
import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import br.com.cactusdigital.erp.vendas.repository.VendedorRepository;
import java.util.List;
import org.mockito.Mockito;

class RelatorioVendasNomesServiceTest {

    @Test
    void cabecalhoResolveClienteEVendedor() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        server.expect(MockRestRequestMatchers.requestTo(org.hamcrest.Matchers.containsString("/api/v1/clientes/nomes")))
                .andRespond(MockRestResponseCreators.withSuccess("{\"7\":\"Maria Silva\"}", MediaType.APPLICATION_JSON));
        server.expect(MockRestRequestMatchers.requestTo(org.hamcrest.Matchers.containsString("/api/v1/colaboradores/nomes")))
                .andRespond(MockRestResponseCreators.withSuccess("{\"50\":\"Joao Vendedor\"}", MediaType.APPLICATION_JSON));
        VendedorRepository repo = Mockito.mock(VendedorRepository.class);
        Vendedor vendedor = new Vendedor();
        vendedor.setId(9L);
        vendedor.setColaboradorId(50L);
        Mockito.when(repo.findAllById(Mockito.anyCollection())).thenReturn(List.of(vendedor));
        RelatorioVendasNomesService service = new RelatorioVendasNomesService(repo, b.build());

        assertThat(service.nomeCliente(7L)).isEqualTo("Maria Silva");
        assertThat(service.nomeVendedor(9L)).isEqualTo("Joao Vendedor");
        assertThat(service.nomeCliente(null)).isEqualTo("Todos");
        assertThat(service.nomeVendedor(null)).isEqualTo("Todos");
    }

    @Test
    void cabecalhoCaiParaIdQuandoLookupFalha() {
        RestClient.Builder b = RestClient.builder().baseUrl("http://cadastro");
        MockRestServiceServer server = MockRestServiceServer.bindTo(b).build();
        server.expect(MockRestRequestMatchers.method(HttpMethod.GET)).andRespond(MockRestResponseCreators.withServerError());
        VendedorRepository repo = Mockito.mock(VendedorRepository.class);
        Mockito.when(repo.findAllById(Mockito.anyCollection())).thenThrow(new IllegalStateException("banco fora"));
        RelatorioVendasNomesService service = new RelatorioVendasNomesService(repo, b.build());

        assertThat(service.nomeCliente(7L)).isEqualTo("#7");
        assertThat(service.nomeVendedor(9L)).isEqualTo("#9");
    }
}
