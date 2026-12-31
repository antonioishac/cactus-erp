package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.entity.Consignacao;
import br.com.cactusdigital.erp.estoque.entity.SituacaoConsignacao;
import br.com.cactusdigital.erp.estoque.entity.TipoConsignacao;
import br.com.cactusdigital.erp.estoque.repository.ConsignacaoRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ConsignacaoServiceTest {

    private final ConsignacaoRepository repository = mock(ConsignacaoRepository.class);
    private final EstoqueMovimentoService movimentos = mock(EstoqueMovimentoService.class);
    private final ConsignacaoService service = new ConsignacaoService(repository, movimentos, mock(DepositoService.class),
            mock(ControleProdutoService.class), mock(org.springframework.transaction.PlatformTransactionManager.class));

    @Test
    void acertoDaEnviadaNaoMovimentaEEncerraSemPassarDoPendente() {
        Consignacao c = new Consignacao();
        c.setTipo(TipoConsignacao.ENVIADA);
        c.setQuantidade(BigDecimal.TEN);
        when(repository.travar(1L)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> service.acertar(1L, new BigDecimal("11"), 1L)).isInstanceOf(BusinessException.class);
        assertThat(service.acertar(1L, BigDecimal.TEN, 1L).situacao()).isEqualTo(SituacaoConsignacao.ENCERRADA);
        verifyNoInteractions(movimentos);
    }
}
