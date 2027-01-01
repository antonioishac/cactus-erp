package br.com.cactusdigital.erp.compras.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.dto.FornecedorCotacaoItemRequest;
import br.com.cactusdigital.erp.compras.dto.FornecedorCotacaoRequest;
import br.com.cactusdigital.erp.compras.entity.CotacaoCompra;
import br.com.cactusdigital.erp.compras.entity.FornecedorCotacao;
import br.com.cactusdigital.erp.compras.entity.FornecedorCotacaoItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoCotacaoCompra;
import br.com.cactusdigital.erp.compras.mapper.ComprasMapper;
import br.com.cactusdigital.erp.compras.repository.CotacaoCompraRepository;
import br.com.cactusdigital.erp.compras.repository.FornecedorCotacaoItemRepository;
import br.com.cactusdigital.erp.compras.repository.FornecedorCotacaoRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class CotacaoSemDuplicidadeTest {

    private final CotacaoCompraRepository cotacoes = mock(CotacaoCompraRepository.class);
    private final FornecedorCotacaoRepository fornecedores = mock(FornecedorCotacaoRepository.class);
    private final FornecedorCotacaoItemRepository itens = mock(FornecedorCotacaoItemRepository.class);
    private final CotacaoCompraService service = new CotacaoCompraService(cotacoes, fornecedores, itens,
            mock(RequisicaoCompraService.class), mock(ComprasMapper.class), mock(CadastroClient.class),
            mock(PlatformTransactionManager.class), mock(br.com.cactusdigital.erp.compras.repository.CotacaoLinkRepository.class));

    @Test
    void mesmoProdutoDeNovoCorrigeOPrecoEmVezDeDobrarAQuantidade() {
        CotacaoCompra cotacao = cotacaoAberta();
        FornecedorCotacao fornecedor = cotacao.getFornecedores().getFirst();
        FornecedorCotacaoItem item = FornecedorCotacaoItem.builder().produtoId(5L).build();
        item.setId(9L);
        fornecedor.getItens().add(item);
        when(fornecedores.findById(2L)).thenReturn(Optional.of(fornecedor));

        service.adicionarItem(1L, 2L,
                new FornecedorCotacaoItemRequest(5L, BigDecimal.TEN, new BigDecimal("3"), null));

        assertThat(fornecedor.getItens()).hasSize(1);
        assertThat(fornecedor.getValorTotal()).isEqualByComparingTo("30");
        verify(itens, never()).save(any());
    }

    @Test
    void mesmoFornecedorDuasVezesERecusado() {
        cotacaoAberta();

        assertThatThrownBy(() -> service.adicionarFornecedor(1L, new FornecedorCotacaoRequest(7L, null, null)))
                .isInstanceOf(ConflictException.class);
    }

    private CotacaoCompra cotacaoAberta() {
        CotacaoCompra cotacao = CotacaoCompra.builder().situacao(SituacaoCotacaoCompra.ABERTA).build();
        cotacao.setId(1L);
        FornecedorCotacao fornecedor = FornecedorCotacao.builder().cotacao(cotacao).fornecedorId(7L).build();
        fornecedor.setId(2L);
        cotacao.getFornecedores().add(fornecedor);
        when(cotacoes.buscarParaAtualizar(1L)).thenReturn(Optional.of(cotacao));
        return cotacao;
    }
}
