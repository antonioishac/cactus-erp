package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.fiscal.client.IntegracaoVendaClient;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class IntegracaoNfeVendaServiceTest {

    private final NotaFiscalEletronicaRepository repository = mock(NotaFiscalEletronicaRepository.class);
    private final IntegracaoVendaClient client = mock(IntegracaoVendaClient.class);
    private final IntegracaoNfeVendaService service = new IntegracaoNfeVendaService(repository, client, mock(FiscalMapper.class));

    private NotaFiscalEletronica nota(Long id, Long origemId, SituacaoNotaFiscal situacao, String total) {
        NotaFiscalEletronica nota = NotaFiscalEletronica.builder().vendaId(5L).notaOrigemId(origemId)
                .situacao(situacao).valorTotal(new BigDecimal(total)).build();
        NotaFiscalEletronicaItem item = NotaFiscalEletronicaItem.builder().produtoId(3L).quantidade(BigDecimal.ONE)
                .valorUnitario(new BigDecimal("100")).valorSt(new BigDecimal("10")).build();
        nota.getItens().add(item);
        when(repository.findById(id)).thenReturn(Optional.of(nota));
        when(client.buscarVenda(5L)).thenReturn(new IntegracaoVendaClient.Venda(1L, 2L, "CONFIRMADA",
                List.of(new IntegracaoVendaClient.Item(3L, 4L, new BigDecimal("100")))));
        return nota;
    }

    @Test
    void devolucaoNaoAutorizadaNaoEstornaNada() {
        nota(2L, 1L, SituacaoNotaFiscal.REJEITADA, "110");
        service.integrar(2L);
        verifyNoInteractions(client);
    }

    @Test
    void devolucaoAutorizadaEstornaEFalhaNoFinanceiroFicaPendente() {
        nota(1L, null, SituacaoNotaFiscal.AUTORIZADA, "220");
        NotaFiscalEletronica devolucao = nota(2L, 1L, SituacaoNotaFiscal.AUTORIZADA, "110");
        when(repository.buscarDevolucoesAtivas(any())).thenReturn(List.of(devolucao));
        doThrow(new IllegalStateException("financeiro fora")).doNothing().when(client).ajustarValorVenda(any(), any());

        service.integrar(2L);
        assertThat(devolucao.getIntegradoEm()).isNull();
        assertThat(devolucao.getIntegracaoErro()).isEqualTo("financeiro fora");

        service.integrar(2L);
        assertThat(devolucao.getIntegradoEm()).isNotNull();
        assertThat(devolucao.getIntegracaoErro()).isNull();
        var ordem = inOrder(client);
        ordem.verify(client).lancarIcmsSt(5L, 1L, 2L, new BigDecimal("10"));
        ordem.verify(client).entradaDevolucao(any(), any(), any(), any(), any());
        ordem.verify(client).ajustarValorVenda(5L, new BigDecimal("110"));
    }

    @Test
    void icmsStDaVendaAutorizadaECobradoUmaVez() {
        nota(1L, null, SituacaoNotaFiscal.AUTORIZADA, "110");
        service.integrar(1L);
        service.integrar(1L);
        verify(client).lancarIcmsSt(5L, 1L, 2L, new BigDecimal("10"));
    }
}
