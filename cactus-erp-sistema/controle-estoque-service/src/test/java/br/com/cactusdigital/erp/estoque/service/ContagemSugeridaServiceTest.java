package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.repository.EstoqueMovimentoRepository;
import br.com.cactusdigital.erp.estoque.repository.InventarioFisicoItemRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ContagemSugeridaServiceTest {

    private final SaldoEstoqueRepository saldos = mock(SaldoEstoqueRepository.class);
    private final InventarioFisicoItemRepository itens = mock(InventarioFisicoItemRepository.class);
    private final ContagemSugeridaService service = new ContagemSugeridaService(saldos,
            mock(EstoqueMovimentoRepository.class), itens, mock(CurvaAbcService.class), mock(DepositoService.class));

    @Test
    void ordenaPorRiscoEIgnoraZeradoSemSinal() {
        List<SaldoEstoque> lista = List.of(saldo(1L, "5"), saldo(2L, "-1"), saldo(3L, "0"), saldo(4L, "3"));
        when(saldos.findAllByDepositoId(9L)).thenReturn(lista);
        when(itens.divergenciasDesde(eq(9L), any())).thenReturn(List.<Object[]>of(new Object[] {4L, 3L}));
        when(itens.produtosContadosDesde(eq(9L), any())).thenReturn(Set.of());

        var sugestoes = service.sugerir(9L, 10);

        assertThat(sugestoes).extracting(s -> s.produtoId()).containsExactly(4L, 2L, 1L);
        assertThat(sugestoes).extracting(s -> s.pontos()).containsExactly(60, 50, 10);
    }

    private static SaldoEstoque saldo(Long produtoId, String quantidade) {
        SaldoEstoque saldo = new SaldoEstoque();
        saldo.setProdutoId(produtoId);
        saldo.setQuantidade(new BigDecimal(quantidade));
        return saldo;
    }
}
