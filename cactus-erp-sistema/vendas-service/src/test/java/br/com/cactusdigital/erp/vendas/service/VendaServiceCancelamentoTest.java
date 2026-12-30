package br.com.cactusdigital.erp.vendas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.vendas.client.EstoqueClient;
import br.com.cactusdigital.erp.vendas.client.FinanceiroClient;
import br.com.cactusdigital.erp.vendas.client.FiscalClient;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VendaServiceCancelamentoTest {

    @Mock VendaCabecalhoRepository repository;
    @Mock EstoqueClient estoqueClient;
    @Mock FinanceiroClient financeiroClient;
    @Mock FiscalClient fiscalClient;
    @Mock org.springframework.transaction.PlatformTransactionManager transactionManager;
    @InjectMocks VendaService service;

    @Test
    void vendaComDevolucaoNaoCancelaNemMexeEmEstoqueOuTitulos() {
        VendaCabecalho venda = VendaCabecalho.builder().situacao(SituacaoVenda.CONFIRMADA).build();
        when(repository.buscarParaAtualizar(1L)).thenReturn(Optional.of(venda));
        when(fiscalClient.temDevolucao(1L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.cancelar(1L));

        assertEquals(SituacaoVenda.CONFIRMADA, venda.getSituacao());
        verifyNoInteractions(estoqueClient, financeiroClient);
    }
}
