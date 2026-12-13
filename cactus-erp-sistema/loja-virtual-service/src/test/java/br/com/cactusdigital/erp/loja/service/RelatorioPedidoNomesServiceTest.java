package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class RelatorioPedidoNomesServiceTest {

    @Test
    void resolveNomeDaLoja() {
        LojaRepository repo = Mockito.mock(LojaRepository.class);
        Loja loja = new Loja();
        loja.setId(4L);
        loja.setNome("Loja Centro");
        Mockito.when(repo.findAllById(Mockito.anyCollection())).thenReturn(List.of(loja));
        RelatorioPedidoNomesService service = new RelatorioPedidoNomesService(repo);

        assertThat(service.nomeLoja(4L)).isEqualTo("Loja Centro");
        assertThat(service.nomeLoja(null)).isEqualTo("Todas");
    }

    @Test
    void lojaCaiParaIdQuandoRepositorioFalha() {
        LojaRepository repo = Mockito.mock(LojaRepository.class);
        Mockito.when(repo.findAllById(Mockito.anyCollection())).thenThrow(new IllegalStateException("banco fora"));

        assertThat(new RelatorioPedidoNomesService(repo).nomeLoja(4L)).isEqualTo("#4");
    }
}
