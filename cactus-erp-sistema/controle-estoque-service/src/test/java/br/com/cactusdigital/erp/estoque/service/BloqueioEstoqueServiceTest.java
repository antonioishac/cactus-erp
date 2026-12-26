package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.dto.BloqueioRequest;
import br.com.cactusdigital.erp.estoque.entity.MotivoBloqueio;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.repository.BloqueioEstoqueRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BloqueioEstoqueServiceTest {

    @Test
    void naoBloqueiaAcimaDoDisponivel() {
        var saldos = mock(SaldoEstoqueRepository.class);
        var saldo = SaldoEstoque.builder().quantidade(BigDecimal.TEN).quantidadeReservada(new BigDecimal("4"))
                .quantidadeBloqueada(new BigDecimal("3")).build();
        when(saldos.buscarParaAtualizar(1L, 2L)).thenReturn(Optional.of(saldo));
        var service = new BloqueioEstoqueService(mock(BloqueioEstoqueRepository.class), saldos, null, null);

        assertThrows(BusinessException.class, () -> service.bloquear(
                new BloqueioRequest(1L, 2L, MotivoBloqueio.AVARIA, new BigDecimal("4"), null)));
    }
}
