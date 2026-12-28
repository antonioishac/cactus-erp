package br.com.cactusdigital.erp.compras.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraItemRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class AvaliacaoFornecedorServiceTest {

    private final RecebimentoCompraItemRepository repository = mock(RecebimentoCompraItemRepository.class);

    @Test
    void contaAtrasoEAtendimentoSemPunirPedidoAindaNoPrazo() {
        LocalDate hoje = LocalDate.now();
        var recebido = item(1L, SituacaoPedidoCompra.RECEBIDO_TOTAL, hoje.minusDays(10), "10", "10");
        var vencido = item(2L, SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO, hoje.minusDays(2), "10", "5");
        var noPrazo = item(3L, SituacaoPedidoCompra.ENVIADO, hoje.plusDays(5), "100", "0");
        when(repository.itensPedidos(any(), any())).thenReturn(List.of(recebido, vencido, noPrazo));
        when(repository.ultimasEntregas(any(), any())).thenReturn(List.<Object[]>of(new Object[] {1L, hoje.minusDays(6)}));

        var avaliacao = new AvaliacaoFornecedorService(repository).avaliar(1L, hoje.minusYears(1)).getFirst();

        assertThat(avaliacao.pedidos()).isEqualTo(2);
        assertThat(avaliacao.pedidosAtrasados()).isEqualTo(2);
        assertThat(avaliacao.atrasoMedioDias()).isEqualByComparingTo("3.0");
        assertThat(avaliacao.percentualAtendido()).isEqualByComparingTo("75.0");
    }

    private static PedidoCompraItem item(Long id, SituacaoPedidoCompra situacao, LocalDate prevista, String pedido, String recebido) {
        var compra = PedidoCompra.builder().id(id).fornecedorId(7L).situacao(situacao).dataPrevistaEntrega(prevista).build();
        return PedidoCompraItem.builder().pedido(compra).quantidade(new BigDecimal(pedido))
                .quantidadeRecebida(new BigDecimal(recebido)).build();
    }
}
