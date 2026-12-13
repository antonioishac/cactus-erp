package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.match.MockRestRequestMatchers;
import org.springframework.test.web.client.response.MockRestResponseCreators;
import org.springframework.web.client.RestClient;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
import java.util.List;
import org.mockito.Mockito;

class RelatorioEstoqueNomesServiceTest {

    @Test
    void resolveNomeDoDepositoLocalESemHttp() {
        DepositoRepository repo = Mockito.mock(DepositoRepository.class);
        Deposito d = new Deposito();
        d.setId(2L);
        d.setNome("Deposito Central");
        Mockito.when(repo.findAllById(Mockito.anyCollection())).thenReturn(List.of(d));

        assertThat(new RelatorioEstoqueNomesService(RestClient.builder().build(), repo).nomeDeposito(2L)).isEqualTo("Deposito Central");
    }

    @Test
    void depositoCaiParaIdQuandoRepositorioFalha() {
        DepositoRepository repo = Mockito.mock(DepositoRepository.class);
        Mockito.when(repo.findAllById(Mockito.anyCollection())).thenThrow(new IllegalStateException("banco fora"));

        assertThat(new RelatorioEstoqueNomesService(RestClient.builder().build(), repo).nomeDeposito(2L)).isEqualTo("#2");
    }
}
