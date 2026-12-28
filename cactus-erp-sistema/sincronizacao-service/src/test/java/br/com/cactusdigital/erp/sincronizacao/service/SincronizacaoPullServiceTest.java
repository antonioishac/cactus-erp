package br.com.cactusdigital.erp.sincronizacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.sincronizacao.client.CadastroBaseClient;
import br.com.cactusdigital.erp.sincronizacao.client.EstoqueClient;
import br.com.cactusdigital.erp.sincronizacao.client.SegurancaClient;
import br.com.cactusdigital.erp.sincronizacao.dto.ProdutoSincronizacaoResponse;
import br.com.cactusdigital.erp.sincronizacao.dto.UpstreamPage;
import br.com.cactusdigital.erp.sincronizacao.exception.SincronizacaoErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Pull de produto: o cadastro (com faixas de preço) chega ao PDV mesmo com o estoque fora do ar. */
class SincronizacaoPullServiceTest {

    private final CadastroBaseClient cadastro = mock(CadastroBaseClient.class);
    private final EstoqueClient estoque = mock(EstoqueClient.class);
    private final SincronizacaoPullService service = new SincronizacaoPullService(cadastro, estoque, mock(SegurancaClient.class));

    @Test
    void estoqueForaDoArNaoDerrubaOPullDeProdutos() {
        ProdutoSincronizacaoResponse produto = mock(ProdutoSincronizacaoResponse.class);
        when(produto.id()).thenReturn(95L);
        when(produto.dataAtualizacao()).thenReturn(Instant.parse("2026-12-19T10:00:00Z"));
        when(produto.comEstoque(any())).thenReturn(produto);
        when(cadastro.listarProdutos(any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(new UpstreamPage<>(List.of(produto), 0, 100, 1, 1, true, true));
        when(estoque.agregarPorEmpresaEProdutos(anyLong(), anyList()))
                .thenThrow(new BusinessException(SincronizacaoErrorCode.FALHA_INTEGRACAO_ESTOQUE, "connection refused"));

        var resposta = service.pullProdutos(1L, null, 0);

        assertThat(resposta.conteudo()).containsExactly(produto);
        verify(produto).comEstoque(BigDecimal.ZERO);
        assertThat(resposta.proximoCursor()).isEqualTo(Instant.parse("2026-12-19T10:00:00Z"));
    }

    @Test
    void produtoForaDaFilialVaiInativoParaOPdv() {
        ProdutoSincronizacaoResponse produto = mock(ProdutoSincronizacaoResponse.class);
        ProdutoSincronizacaoResponse inativo = mock(ProdutoSincronizacaoResponse.class);
        when(produto.id()).thenReturn(95L);
        when(produto.inativado()).thenReturn(inativo);
        when(inativo.id()).thenReturn(95L);
        when(inativo.comEstoque(any())).thenReturn(inativo);
        when(cadastro.listarProdutos(any(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn(new UpstreamPage<>(List.of(produto), 0, 100, 1, 1, true, true));
        when(cadastro.produtosIndisponiveis(2L, List.of(95L))).thenReturn(List.of(95L));

        assertThat(service.pullProdutos(2L, null, 0).conteudo()).containsExactly(inativo);
    }
}
