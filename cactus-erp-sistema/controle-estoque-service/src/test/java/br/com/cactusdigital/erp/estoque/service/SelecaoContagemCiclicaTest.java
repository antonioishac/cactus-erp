package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.estoque.dto.CurvaAbcItemResponse;
import br.com.cactusdigital.erp.estoque.dto.InventarioFisicoAbrirRequest;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoInventario;
import br.com.cactusdigital.erp.estoque.repository.InventarioFisicoItemRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEnderecoRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SelecaoContagemCiclicaTest {

    private final CurvaAbcService curva = mock(CurvaAbcService.class);
    private final InventarioFisicoItemRepository itens = mock(InventarioFisicoItemRepository.class);
    private final SelecaoContagemCiclica selecao =
            new SelecaoContagemCiclica(curva, mock(SaldoEnderecoRepository.class), itens);

    @Test
    void combinaClasseEContagemRecenteETrataSemSaidaComoC() {
        when(curva.calcular(1L, 90)).thenReturn(List.of(
                new CurvaAbcItemResponse(10L, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, "A")));
        when(itens.produtosContadosDesde(eq(1L), any())).thenReturn(Set.of(30L));

        var resultado = selecao.filtrar(List.of(saldo(10L), saldo(20L), saldo(30L)),
                new InventarioFisicoAbrirRequest(1L, 1L, TipoInventario.CEGA, List.of("C"), null, 30, null));

        assertThat(resultado).extracting(SaldoEstoque::getProdutoId).containsExactly(20L);
    }

    private static SaldoEstoque saldo(long produtoId) {
        SaldoEstoque saldo = mock(SaldoEstoque.class);
        when(saldo.getProdutoId()).thenReturn(produtoId);
        return saldo;
    }
}
