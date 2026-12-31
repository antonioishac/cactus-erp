package br.com.cactusdigital.erp.compras.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.cactusdigital.erp.compras.client.FinanceiroClient;
import br.com.cactusdigital.erp.compras.client.GerarContasPagarClientRequest;
import br.com.cactusdigital.erp.compras.client.ParcelaFinanceiroClientRequest;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ParcelasEmCentavosTest {

    @Test
    void cemEmTresParcelasViraCentavosSemPerderNada() {
        FinanceiroClient financeiro = mock(FinanceiroClient.class);
        PedidoCompraService service = new PedidoCompraService(null, null, null, null, null, financeiro, null, null,
                null, null, null, null);
        PedidoCompra pedido = PedidoCompra.builder().valorTotal(new BigDecimal("100")).quantidadeParcelas(3).build();

        service.gerarContasPagar(pedido);

        var enviado = ArgumentCaptor.forClass(GerarContasPagarClientRequest.class);
        verify(financeiro).gerarContasPagar(enviado.capture());
        assertThat(enviado.getValue().parcelas()).extracting(ParcelaFinanceiroClientRequest::valor)
                .containsExactly(new BigDecimal("33.33"), new BigDecimal("33.33"), new BigDecimal("33.34"));
    }
}
