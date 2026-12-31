package br.com.cactusdigital.erp.compras.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class CustoECondicaoTest {

    @Test
    void custoEliquidoDeDescontoComFreteRateadoNaUnidadeDeEstoque() {
        PedidoCompra pedido = PedidoCompra.builder().valorTotal(new BigDecimal("1210")).build();
        PedidoCompraItem comDesconto = item("100", "900", "1");
        PedidoCompraItem caixa = item("10", "200", "12");
        pedido.getItens().add(comDesconto);
        pedido.getItens().add(caixa);

        // 1.100 líquidos + 110 de frete = 10% em cima de cada item
        assertThat(RecebimentoCompraService.custoUnitarioEstoque(pedido, comDesconto)).isEqualByComparingTo("9.9");
        assertThat(RecebimentoCompraService.custoUnitarioEstoque(pedido, caixa)).isEqualByComparingTo("1.833333");
    }

    @Test
    void condicoesEPrazoDaCotacaoViramParcelasEPrevisao() {
        PedidoCompra pedido = pedidoDeHoje();
        CondicaoCotada.aplicar(pedido, "30/60/90 dias", "10 dias");
        assertThat(pedido.getQuantidadeParcelas()).isEqualTo(3);
        assertThat(pedido.getDiaPrimeiroVencimento()).isEqualTo(30);
        assertThat(pedido.getIntervaloEntreParcelas()).isEqualTo(30);
        assertThat(pedido.getDataPrevistaEntrega()).isEqualTo(LocalDate.of(2026, 1, 20));
    }

    @Test
    void condicaoIrregularOuTextoLivreSoVaiNaObservacao() {
        PedidoCompra pedido = pedidoDeHoje();
        CondicaoCotada.aplicar(pedido, "28/35/63", "na próxima semana");
        assertThat(pedido.getQuantidadeParcelas()).isNull();
        assertThat(pedido.getDataPrevistaEntrega()).isNull();
        assertThat(pedido.getObservacao()).isEqualTo("Condições cotadas: 28/35/63");
    }

    private static PedidoCompra pedidoDeHoje() {
        return PedidoCompra.builder().dataPedido(LocalDate.of(2026, 1, 10)).build();
    }

    private static PedidoCompraItem item(String quantidade, String total, String fator) {
        return PedidoCompraItem.builder().quantidade(new BigDecimal(quantidade)).valorTotal(new BigDecimal(total))
                .fatorConversaoEstoque(new BigDecimal(fator)).build();
    }
}
