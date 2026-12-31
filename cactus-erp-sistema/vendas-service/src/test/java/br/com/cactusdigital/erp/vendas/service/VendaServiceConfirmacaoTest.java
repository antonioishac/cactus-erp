package br.com.cactusdigital.erp.vendas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.saga.SagaOrchestrator;
import br.com.cactusdigital.erp.vendas.client.DisponibilidadeFilialClient;
import br.com.cactusdigital.erp.vendas.client.EstoqueClient;
import br.com.cactusdigital.erp.vendas.client.EstoqueMovimentoClientRequest;
import br.com.cactusdigital.erp.vendas.client.FinanceiroClient;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import br.com.cactusdigital.erp.vendas.entity.VendaCondicoesPagamento;
import br.com.cactusdigital.erp.vendas.entity.VendaCondicoesParcela;
import br.com.cactusdigital.erp.vendas.entity.VendaItem;
import br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(MockitoExtension.class)
class VendaServiceConfirmacaoTest {

    @Mock VendaCabecalhoRepository repository;
    @Mock EstoqueClient estoqueClient;
    @Mock FinanceiroClient financeiroClient;
    @Mock br.com.cactusdigital.erp.vendas.mapper.VendasMapper mapper;
    @Mock org.springframework.context.ApplicationEventPublisher eventPublisher;
    @Mock DisponibilidadeFilialClient disponibilidadeClient;
    @Mock AlcadaDescontoService alcadaService;
    @Mock SagaAuditoriaService sagaAuditoriaService;
    @Mock PlatformTransactionManager transactionManager;
    @Spy SagaOrchestrator sagaOrchestrator = new SagaOrchestrator();
    @InjectMocks VendaService service;

    VendaCabecalho venda;

    @BeforeEach
    void montar() {
        VendaCondicoesPagamento condicoes = VendaCondicoesPagamento.builder()
                .parcelas(new ArrayList<>(List.of(VendaCondicoesParcela.builder().parcela(1).dias(30).build())))
                .build();
        venda = VendaCabecalho.builder().situacao(SituacaoVenda.RASCUNHO).condicoesPagamento(condicoes)
                .valorTotal(BigDecimal.TEN).dataVenda(LocalDate.now())
                .itens(new ArrayList<>(List.of(
                        VendaItem.builder().produtoId(1L).depositoId(1L).quantidade(BigDecimal.ONE).build())))
                .build();
        when(repository.buscarParaAtualizar(1L)).thenReturn(Optional.of(venda));
    }

    @Test
    void falhaNoFinanceiroDevolveOEstoqueELiberaAVenda() {
        doAnswer(i -> {
            assertNotNull(venda.getConfirmacaoIniciadaEm()); // marcada enquanto há chamada remota
            throw new IllegalStateException("financeiro fora do ar");
        }).when(financeiroClient).gerarContasReceber(any());

        assertThrows(IllegalStateException.class, () -> service.confirmar(1L));

        var ordem = inOrder(estoqueClient);
        ordem.verify(estoqueClient).registrarSaida(any());
        ordem.verify(estoqueClient).registrarEntrada(any());
        assertEquals(SituacaoVenda.RASCUNHO, venda.getSituacao());
        assertNull(venda.getConfirmacaoIniciadaEm());
    }

    @Test
    void falhaNaConsultaDeDisponibilidadeLiberaAVendaSemBaixarNada() {
        doThrow(new IllegalStateException("cadastro fora do ar"))
                .when(disponibilidadeClient).indisponiveis(any(), any());

        assertThrows(IllegalStateException.class, () -> service.confirmar(1L));

        verifyNoInteractions(estoqueClient, financeiroClient);
        assertNull(venda.getConfirmacaoIniciadaEm());
    }

    @Test
    void confirmacaoEmAndamentoNaoBaixaEstoqueDeNovoNemCancela() {
        venda.setConfirmacaoIniciadaEm(Instant.now());

        assertThrows(ConflictException.class, () -> service.confirmar(1L));
        assertThrows(ConflictException.class, () -> service.cancelar(1L));

        verifyNoInteractions(estoqueClient, financeiroClient);
    }

    @Test
    void falhaAoConcluirCompensaEstoqueETitulos() {
        // outra execução assumiu a marca enquanto as chamadas remotas rodavam
        doAnswer(i -> {
            venda.setConfirmacaoIniciadaEm(VendaService.MARCA_VENCIDA);
            return null;
        }).when(financeiroClient).gerarContasReceber(any());

        assertThrows(ConflictException.class, () -> service.confirmar(1L));

        verify(financeiroClient).estornarContasDeVenda(any());
        verify(estoqueClient).registrarEntrada(any());
        assertEquals(SituacaoVenda.RASCUNHO, venda.getSituacao());
    }

    @Test
    void baixaSemRespostaEDesfeitaCondicionalmenteEARepeticaoUsaAMesmaChave() {
        doThrow(new IllegalStateException("timeout")).when(estoqueClient).registrarSaida(any());

        assertThrows(IllegalStateException.class, () -> service.confirmar(1L));
        assertThrows(IllegalStateException.class, () -> service.confirmar(1L));

        var baixas = org.mockito.ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        var estornos = org.mockito.ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient, times(2)).registrarSaida(baixas.capture());
        verify(estoqueClient, times(2)).registrarEntrada(estornos.capture());
        assertEquals(baixas.getAllValues().get(0).chaveIdempotencia(), baixas.getAllValues().get(1).chaveIdempotencia());
        assertEquals(baixas.getValue().chaveIdempotencia(), estornos.getValue().chaveDesfeita());
        assertTrue(estornos.getValue().somenteSeAplicada());
        assertNull(baixas.getValue().custoUnitario()); // preço de venda não é custo: o estoque valoriza pelo médio/FIFO
        assertNull(estornos.getValue().custoUnitario());
        assertNull(venda.getConfirmacaoIniciadaEm()); // tudo desfeito: pode editar e tentar de novo
    }

    @Test
    void compensacaoQueFalhaDeixaPendenciaQuePermiteRetomarMasNaoEditar() {
        doThrow(new IllegalStateException("financeiro fora do ar")).when(financeiroClient).gerarContasReceber(any());
        doThrow(new IllegalStateException("estoque fora do ar")).when(estoqueClient).registrarEntrada(any());

        assertThrows(IllegalStateException.class, () -> service.confirmar(1L));

        assertEquals(VendaService.MARCA_VENCIDA, venda.getConfirmacaoIniciadaEm());
        when(repository.findById(1L)).thenReturn(Optional.of(venda));
        assertThrows(ConflictException.class, () -> service.removerItem(1L, 1L));
    }

    @Test
    void cancelarRascunhoComConfirmacaoInterrompidaDevolveSoOQueFoiBaixado() {
        venda.setConfirmacaoIniciadaEm(VendaService.MARCA_VENCIDA);

        service.cancelar(1L);

        var estorno = org.mockito.ArgumentCaptor.forClass(EstoqueMovimentoClientRequest.class);
        verify(estoqueClient).registrarEntrada(estorno.capture());
        assertTrue(estorno.getValue().somenteSeAplicada());
        verify(financeiroClient).estornarContasDeVenda(any());
        assertEquals(SituacaoVenda.CANCELADA, venda.getSituacao());
    }

    @Test
    void produtoInativoNaoConfirmaNemBaixaEstoque() {
        doThrow(new br.com.cactusdigital.erp.common.exception.BusinessException(
                br.com.cactusdigital.erp.common.exception.ErroComumCode.PRODUTO_INATIVO))
                .when(disponibilidadeClient).exigirAtivos(any());

        assertThrows(br.com.cactusdigital.erp.common.exception.BusinessException.class, () -> service.confirmar(1L));

        verifyNoInteractions(estoqueClient, financeiroClient);
        assertNull(venda.getConfirmacaoIniciadaEm());
    }
}

