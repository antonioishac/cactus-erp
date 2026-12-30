package br.com.cactusdigital.erp.loja.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.loja.client.ErpClient;
import br.com.cactusdigital.erp.loja.entity.IntegracaoFinanceira;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoFinanceira;
import br.com.cactusdigital.erp.loja.repository.IntegracaoFinanceiraRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ErpSincronizacaoOrdemTest {

    /** O lançamento já falhou uma vez, então a consulta traz a baixa (0 tentativas) antes dele. */
    @Test
    void baixaSaiNaMesmaRodadaDoLancamentoRetentado() {
        ErpClient erp = mock(ErpClient.class);
        IntegracaoFinanceiraRepository financeira = mock(IntegracaoFinanceiraRepository.class);
        IntegracaoFinanceira lancamento = item(TipoIntegracaoFinanceira.LANCAR, 1);
        IntegracaoFinanceira baixa = item(TipoIntegracaoFinanceira.BAIXAR, 0);
        when(financeira.findTop200BySituacaoNotOrderByTentativasAscIdAsc(SituacaoIntegracao.ENVIADO))
                .thenReturn(List.of(baixa, lancamento));
        when(financeira.findByPedidoIdAndTipo(5L, TipoIntegracaoFinanceira.LANCAR)).thenReturn(Optional.of(lancamento));
        when(financeira.save(any())).thenAnswer(i -> i.getArgument(0));
        var service = new ErpSincronizacaoService(erp,
                mock(br.com.cactusdigital.erp.loja.repository.IntegracaoEstoqueRepository.class), financeira,
                null, null, null, null, null, null);

        service.sincronizarLoja(1L, null);

        verify(erp).receberTitulo(5L, baixa.getContaBancariaId(), baixa.getDataEmissao());
    }

    private static IntegracaoFinanceira item(TipoIntegracaoFinanceira tipo, int tentativas) {
        return IntegracaoFinanceira.builder().pedidoId(5L).tipo(tipo).tentativas(tentativas)
                .situacao(SituacaoIntegracao.PENDENTE).build();
    }
}
