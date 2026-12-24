package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.entity.ProdutoUnidade;
import br.com.cactuserp.pdv.entity.SimNao;
import br.com.cactuserp.pdv.repository.PesquisaProdutoRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.ProdutoUnidadeRepository;
import br.com.cactuserp.pdv.service.dto.PesquisarProdutoDTO;
import br.com.cactuserp.pdv.service.dto.ResultadoPesquisaProduto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Regressão do bug relatado ao testar (2026-08-23): produto vendido por
 * peso sem GTIN nem código de balança (ex: "Banana Nanica", cadastro real
 * usado no teste manual) ficava com código {@code null}/vazio assim que o
 * operador filtrava a busca por nome. {@link ProdutoService#paraPesquisa}
 * é o ponto único que decide o código de volta — {@code codigo=null} +
 * {@code vendidoPorPeso=true} é o sinal que {@code PesquisaProdutoController}/
 * {@code Pdv4Controller} usam pra saber que dá pra selecionar mesmo assim
 * (pesa ao vivo em vez de precisar de um código).
 */
class ProdutoServiceTest {

    private ProdutoRepository produtoRepository;
    private ProdutoUnidadeRepository produtoUnidadeRepository;
    private PesquisaProdutoRepository pesquisaRepository;
    private br.com.cactuserp.pdv.repository.ProdutoCodigoBarrasRepository codigoBarrasRepository;
    private ProdutoService service;

    @BeforeEach
    void setUp() {
        produtoRepository = mock(ProdutoRepository.class);
        produtoUnidadeRepository = mock(ProdutoUnidadeRepository.class);
        pesquisaRepository = mock(PesquisaProdutoRepository.class);
        codigoBarrasRepository = org.mockito.Mockito.mock(
                br.com.cactuserp.pdv.repository.ProdutoCodigoBarrasRepository.class);
        service = new ProdutoService(produtoRepository, produtoUnidadeRepository, pesquisaRepository,
                codigoBarrasRepository);
    }

    private Produto banana() {
        Produto produto = new Produto();
        produto.setId(19L);
        produto.setNome("Banana Nanica");
        produto.setDescricaoPdv("BANANA NANICA");
        produto.setGtin(null);
        produto.setCodigoBalanca(null);
        produto.setProdutoUnidade(2L);
        produto.setValorVenda(new BigDecimal("5.99"));
        return produto;
    }

    private ProdutoUnidade kg() {
        ProdutoUnidade unidade = new ProdutoUnidade();
        unidade.setSigla("KG");
        unidade.setPodeFracionar(SimNao.S);
        return unidade;
    }

    private static PesquisarProdutoDTO dto(long id) {
        return new PesquisarProdutoDTO(id, "789" + id, "PRODUTO " + id, "UN", BigDecimal.ONE, false);
    }

    @Test
    @DisplayName("pesquisa pede limite+1 ao repositório e devolve no máximo 'limite' linhas, marcando truncado")
    void pesquisaLimitaELinhasEMarcaTruncado() {
        List<PesquisarProdutoDTO> cinquentaEUma = java.util.stream.LongStream.rangeClosed(1, 51)
                .mapToObj(ProdutoServiceTest::dto).toList();
        when(pesquisaRepository.pesquisar("arroz", 51)).thenReturn(cinquentaEUma);

        ResultadoPesquisaProduto r = service.pesquisar("arroz", 50);

        assertThat(r.itens()).hasSize(50);
        assertThat(r.truncado()).isTrue();
        verify(pesquisaRepository).pesquisar("arroz", 51);
        verifyNoMoreInteractions(pesquisaRepository);
        verifyNoInteractions(produtoRepository, produtoUnidadeRepository); // sem findAll e sem findById por linha
    }

    @Test
    @DisplayName("resultado dentro do limite não é marcado como truncado")
    void resultadoPequenoNaoTruncado() {
        when(pesquisaRepository.pesquisar(null, 51)).thenReturn(List.of(dto(1), dto(2)));

        ResultadoPesquisaProduto r = service.pesquisar(null, 50);

        assertThat(r.itens()).hasSize(2);
        assertThat(r.truncado()).isFalse();
    }

    @Test
    @DisplayName("paraPesquisa usa o limite padrão da tela")
    void paraPesquisaUsaLimitePadrao() {
        when(pesquisaRepository.pesquisar("x", ProdutoService.LIMITE_PESQUISA + 1)).thenReturn(List.of(dto(1)));

        assertThat(service.paraPesquisa("x")).hasSize(1);
    }

    @Test
    @DisplayName("Produto inativado no ERP não é encontrado por código, balança, nome nem pesquisa")
    void produtoInativoNaoSeVende() {
        Produto inativo = banana();
        inativo.setGtin("789");
        inativo.setCodigoBalanca(7);
        inativo.setSituacao("I");
        when(produtoRepository.findByGtin("789")).thenReturn(Optional.of(inativo));
        when(produtoRepository.findByCodigoBalanca(7)).thenReturn(Optional.of(inativo));
        when(produtoRepository.buscarPorDescricao("banana")).thenReturn(List.of(inativo));

        assertThat(service.buscarPorCodigo("789")).isEmpty();
        assertThat(service.buscarPorCodigoBalanca(7)).isEmpty();
        assertThat(service.buscarPorDescricao("banana")).isEmpty();

        inativo.setSituacao("A");
        assertThat(service.buscarPorCodigo("789")).isPresent();
    }

    @Test
    @DisplayName("consultar: código exato não dispara a busca textual")
    void consultarPorGtinExato() {
        Produto p = banana();
        when(produtoRepository.findByGtin("789")).thenReturn(Optional.of(p));
        var r = service.consultar("789", 50);
        assertThat(r.itens()).containsExactly(p);
        verifyNoInteractions(pesquisaRepository);
    }

    @Test
    @DisplayName("consultar: busca textual é limitada, carrega entidades em uma query e preserva a ordem")
    void consultarTextoLimitadoSemNMaisUm() {
        Produto a = banana(); a.setId(1L);
        Produto b = banana(); b.setId(2L);
        when(pesquisaRepository.pesquisar("banana", 3)).thenReturn(List.of(
                new PesquisarProdutoDTO(2L, null, "B", "KG", BigDecimal.ONE, true),
                new PesquisarProdutoDTO(1L, null, "A", "KG", BigDecimal.ONE, true),
                new PesquisarProdutoDTO(9L, null, "C", "KG", BigDecimal.ONE, true)));
        when(produtoRepository.findAllById(List.of(2L, 1L))).thenReturn(List.of(a, b));
        var r = service.consultar("banana", 2);
        assertThat(r.itens()).containsExactly(b, a);
        assertThat(r.truncado()).isTrue();
        verify(produtoRepository, org.mockito.Mockito.never()).buscarPorDescricao(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    @DisplayName("consultar: termo vazio não consulta nada")
    void consultarVazio() {
        assertThat(service.consultar("  ", 50).itens()).isEmpty();
        verifyNoInteractions(pesquisaRepository);
    }

    @Test
    void codigoDeEmbalagemVendeAQuantidadeDoFator() {
        Produto produto = new Produto();
        produto.setId(7L);
        var caixa = new br.com.cactuserp.pdv.entity.ProdutoCodigoBarras();
        caixa.setProdutoId(7L);
        caixa.setFator(new java.math.BigDecimal("12.000000"));
        org.mockito.Mockito.when(produtoRepository.findByGtin("17891000100100")).thenReturn(java.util.Optional.empty());
        org.mockito.Mockito.when(codigoBarrasRepository.findByCodigo("17891000100100")).thenReturn(java.util.Optional.of(caixa));
        org.mockito.Mockito.when(produtoRepository.findById(7L)).thenReturn(java.util.Optional.of(produto));

        var lido = service.buscarPorCodigoBarras("17891000100100").orElseThrow();

        org.assertj.core.api.Assertions.assertThat(lido.produto()).isSameAs(produto);
        org.assertj.core.api.Assertions.assertThat(lido.fator()).isEqualByComparingTo("12");
        org.assertj.core.api.Assertions.assertThat(lido.embalagem()).isTrue();
    }
}
