package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuiosqueServiceTest {

    private final ProdutoService produtos = mock(ProdutoService.class);
    private final BalancaService balanca = mock(BalancaService.class);
    private final QuiosqueService quiosque =
            new QuiosqueService(produtos, balanca, mock(TipoPagamentoRepository.class), "7, 9");

    private Produto produto(String codigo, String preco, Long subgrupo) {
        Produto p = mock(Produto.class);
        when(p.getValorVenda()).thenReturn(new BigDecimal(preco));
        when(p.getProdutoSubgrupo()).thenReturn(subgrupo);
        when(produtos.buscarPorCodigo(codigo)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void liberaProdutoComum() {
        produto("789", "5.00", 1L);
        var leitura = quiosque.ler(null, " 789 ");
        assertThat(leitura.situacao()).isEqualTo(QuiosqueService.Situacao.LIBERADO);
        assertThat(leitura.quantidade()).isEqualByComparingTo("1");
    }

    @Test
    void subgrupoRestritoPedeAtendenteEPrecoZeroERecusado() {
        produto("111", "5.00", 9L);
        produto("222", "0", 1L);
        assertThat(quiosque.ler(null, "111").situacao()).isEqualTo(QuiosqueService.Situacao.EXIGE_ATENDENTE);
        assertThat(quiosque.ler(null, "222").situacao()).isEqualTo(QuiosqueService.Situacao.RECUSADO);
    }

    @Test
    void flagDeIdadeDoProdutoPedeAtendenteMesmoForaDosSubgruposRestritos() {
        Produto p = produto("333", "5.00", 1L);
        when(p.exigeVerificacaoIdade()).thenReturn(true);
        assertThat(quiosque.ler(null, "333").situacao()).isEqualTo(QuiosqueService.Situacao.EXIGE_ATENDENTE);
    }

    @Test
    void produtoPorPesoUsaABalancaESemPesoERecusado() {
        Produto p = produto("333", "10.00", 1L);
        when(balanca.vendidoPorPeso(p)).thenReturn(true);
        when(balanca.lerPesoAoVivo(any())).thenReturn(Optional.of(new BigDecimal("0.750")), Optional.empty());
        assertThat(quiosque.ler(null, "333").quantidade()).isEqualByComparingTo("0.750");
        assertThat(quiosque.ler(null, "333").situacao()).isEqualTo(QuiosqueService.Situacao.RECUSADO);
    }

    @Test
    void produtoTocadoNaListaSegueAsMesmasRegras() {
        Produto p = produto("444", "5.00", 9L);
        assertThat(quiosque.escolher(null, p).situacao()).isEqualTo(QuiosqueService.Situacao.EXIGE_ATENDENTE);
    }

    @Test
    void codigoDesconhecido() {
        when(produtos.buscarPorCodigo("x")).thenReturn(Optional.empty());
        when(balanca.tentarDecodificar(any(), any())).thenReturn(Optional.empty());
        assertThat(quiosque.ler(null, "x").situacao()).isEqualTo(QuiosqueService.Situacao.NAO_ENCONTRADO);
    }
}
