package br.com.cactusdigital.erp.cadastro.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.cadastro.dto.PrecoVendaRequest;
import br.com.cactusdigital.erp.cadastro.entity.Produto;
import br.com.cactusdigital.erp.cadastro.mapper.ProdutoMapperImpl;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Troca de preço feita pelo agente de preço: só o valor de venda muda e o produto é carimbado para o PDV. */
class PrecoVendaProdutoTest {

    @Test
    void trocaSoOPrecoECarimbaOProduto() {
        ProdutoRepository repositorio = mock(ProdutoRepository.class);
        ProdutoServiceImpl servico = new ProdutoServiceImpl(repositorio, null, null, null, null, null, null, null, null, new ProdutoMapperImpl(), org.mockito.Mockito.mock(br.com.cactusdigital.erp.cadastro.service.HistoricoPrecoService.class));
        Produto produto = Produto.builder().nome("Café").valorCusto(new BigDecimal("8.00")).valorVenda(new BigDecimal("10.00")).build();
        produto.setId(5L);
        produto.setDataAtualizacao(Instant.parse("2026-01-01T00:00:00Z"));
        when(repositorio.findById(5L)).thenReturn(Optional.of(produto));

        var resposta = servico.atualizarPrecoVenda(5L, new PrecoVendaRequest(new BigDecimal("12.90")));

        assertThat(resposta.valorVenda()).isEqualByComparingTo("12.90");
        assertThat(produto.getValorCusto()).isEqualByComparingTo("8.00");
        assertThat(produto.getDataAtualizacao()).isAfter(Instant.parse("2026-01-01T00:00:00Z"));
    }

    @Test
    void gravarCustoDaFichaRegistraOHistorico() {
        ProdutoRepository repositorio = mock(ProdutoRepository.class);
        var historico = mock(br.com.cactusdigital.erp.cadastro.service.HistoricoPrecoService.class);
        ProdutoServiceImpl servico = new ProdutoServiceImpl(repositorio, null, null, null, null, null, null, null, null, new ProdutoMapperImpl(), historico);
        Produto produto = Produto.builder().nome("Pão").valorCusto(new BigDecimal("8.00")).valorVenda(new BigDecimal("10.00")).build();
        produto.setId(5L);
        when(repositorio.findById(5L)).thenReturn(Optional.of(produto));

        servico.atualizarCusto(5L, new BigDecimal("6.50"), "CUSTO_FICHA");

        org.mockito.Mockito.verify(historico).registrar(5L, new BigDecimal("8.00"), new BigDecimal("6.50"), "CUSTO_FICHA");
        assertThat(produto.getValorCusto()).isEqualByComparingTo("6.50");
        assertThat(produto.getValorVenda()).isEqualByComparingTo("10.00");
    }
}
