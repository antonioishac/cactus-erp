package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.StatusVenda;
import br.com.cactuserp.pdv.repository.PdvTotalTipoPagamentoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaDetalheHistoricoRepository;
import br.com.cactuserp.pdv.repository.PdvVendaDetalheRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OfertaRecalculoTest {

    @Test
    void itemComAdicionaisRecalculaAsOfertas() {
        var detalhes = mock(PdvVendaDetalheRepository.class);
        when(detalhes.save(any())).thenAnswer(i -> i.getArgument(0));
        var ofertas = mock(OfertaPdvService.class);
        var preco = mock(FaixaPrecoService.ResultadoFaixa.class);
        when(preco.getPrecoUnitario()).thenReturn(BigDecimal.TEN);
        var faixa = mock(FaixaPrecoService.class, i -> preco);
        var service = new VendaService(mock(PdvVendaCabecalhoRepository.class), detalhes,
                mock(PdvVendaDetalheHistoricoRepository.class), mock(PdvTotalTipoPagamentoRepository.class),
                mock(SessaoPdv.class, RETURNS_DEEP_STUBS), mock(DispositivoInfoService.class),
                faixa, mock(EstoqueMovimentoService.class),
                mock(FiadoService.class), mock(CalculoTributarioService.class), ofertas);
        var cupom = new PdvVendaCabecalho();
        cupom.setStatusVenda(StatusVenda.A);
        var produto = new Produto();
        produto.setValorVenda(BigDecimal.TEN);
        service.adicionarItemComOpcoes(cupom, produto, BigDecimal.ONE,
                new OpcaoProdutoService.Selecao(new BigDecimal("3"), "+ bacon"));

        verify(ofertas).aplicar(cupom);
    }

    @Test
    void linhaDeContaNaoEntraEmOferta() {
        var d = new PdvVendaDetalhe();
        d.setQuantidade(BigDecimal.ONE);
        d.setValorUnitario(BigDecimal.TEN);
        d.setContaAbertaItem(new ContaAbertaItem());

        assertThat(OfertaPdvService.linhaDe(d, 1L)).isNull();
    }

    @Test
    void descontoManualNoItemRecalculaORestoDoCombo() {
        var desconto = mock(DescontoAcrescimoService.class);
        var detalhes = mock(PdvVendaDetalheRepository.class);
        var cupom = new PdvVendaCabecalho();
        var atualizado = new PdvVendaDetalhe();
        atualizado.setPdvVendaCabecalho(cupom);
        var item = new PdvVendaDetalhe();
        when(desconto.aplicarEmItem(item, null, BigDecimal.ONE, null, null)).thenReturn(atualizado);
        var ofertas = new OfertaPdvService(mock(ErpSincronizacaoClient.class),
                mock(org.springframework.jdbc.core.JdbcTemplate.class), detalhes, desconto, "1");

        ofertas.aplicarAjusteNoItem(item, null, BigDecimal.ONE, null, null);

        verify(desconto).aplicarOfertas(cupom, java.util.Map.of(), java.util.Map.of());
    }
}
