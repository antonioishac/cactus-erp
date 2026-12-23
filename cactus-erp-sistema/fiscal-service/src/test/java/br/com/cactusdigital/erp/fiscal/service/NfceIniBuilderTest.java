package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class NfceIniBuilderTest {

    private final NfceIniBuilder builder = new NfceIniBuilder();

    private String ini(String forma) {
        NotaFiscalConsumidor nota = new NotaFiscalConsumidor();
        nota.setId(1L);
        nota.setSerie("1");
        nota.setNumero(10L);
        nota.setValorTotal(new BigDecimal("159.90"));
        NotaFiscalConsumidorItem item = new NotaFiscalConsumidorItem();
        item.setNumeroItem(1);
        item.setDescricao("Camiseta");
        item.setNcm("61091000");
        item.setCsosn("102");
        item.setQuantidade(BigDecimal.ONE);
        item.setValorUnitario(new BigDecimal("159.90"));
        item.setValorTotal(new BigDecimal("159.90"));
        nota.getItens().add(item);
        PedidoLojaClienteDTO pedido = new PedidoLojaClienteDTO(3L, 1L, 1L, "Carla", null, null, null, null, null, null,
                null, null, null, forma, null, null, new BigDecimal("159.90"), "PAGO", List.of());
        return builder.construirIniNfce(nota, mock(EmpresaFiscalDTO.class), pedido);
    }

    @Test
    void pagamentoUnicoComCodigoDaFormaEscolhida() {
        assertThat(ini("PIX")).contains("[pag001]\r\ntPag=17\r\nvPag=159.90");
        assertThat(ini("CARTAO_CREDITO")).contains("tPag=03\r\ntpIntegra=2\r\nvPag=159.90");
        assertThat(ini("BOLETO")).contains("tPag=15");
    }

    @Test
    void formaDesconhecidaViraOutrosComDescricao() {
        assertThat(ini("VALE")).contains("tPag=99\r\nxPag=Outros\r\nvPag=159.90");
        assertThat(ini(null)).contains("tPag=99");
    }

    @Test
    void pisECofinsSemDestaqueNoSimples() {
        assertThat(ini("PIX")).contains("[PIS001]\r\nCST=49\r\n").contains("[COFINS001]\r\nCST=49\r\n");
    }

    @Test
    void presencaDeEntregaEmDomicilio() {
        assertThat(ini("PIX")).contains("indPres=4");
    }

    @Test
    void regimeNormalComItemSoDeSimplesEhRecusadoEmVezDeEmitirTributoErrado() {
        EmpresaFiscalDTO normal = mock(EmpresaFiscalDTO.class);
        org.mockito.Mockito.when(normal.crt()).thenReturn("3");
        PedidoLojaClienteDTO pedido = new PedidoLojaClienteDTO(3L, 1L, 1L, "Carla", null, null, null, null, null, null,
                null, null, null, "PIX", null, null, BigDecimal.TEN, "PAGO", List.of());

        NotaFiscalConsumidor soSimples = new NotaFiscalConsumidor();
        NotaFiscalConsumidorItem item = new NotaFiscalConsumidorItem();
        item.setNumeroItem(1);
        item.setCsosn("102");
        soSimples.getItens().add(item);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> builder.construirIniNfce(soSimples, normal, pedido))
                .isInstanceOf(br.com.cactusdigital.erp.common.exception.BusinessException.class);
    }
}
