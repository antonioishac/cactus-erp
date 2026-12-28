package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.PlanoInspecao;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.repository.BloqueioEstoqueRepository;
import br.com.cactusdigital.erp.estoque.repository.InspecaoQualidadeRepository;
import br.com.cactusdigital.erp.estoque.repository.PlanoInspecaoRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class QuarentenaQualidadeServiceTest {

    @Test
    void bloqueiaSoAOrigemPrevistaNoPlano() {
        var planos = mock(PlanoInspecaoRepository.class);
        var bloqueios = mock(BloqueioEstoqueRepository.class);
        var saldos = mock(SaldoEstoqueRepository.class);
        var plano = new PlanoInspecao();
        plano.setAtivo(true);
        plano.setInspecionarProducao(true);
        var saldo = SaldoEstoque.builder().quantidade(BigDecimal.TEN).quantidadeReservada(BigDecimal.ZERO)
                .quantidadeBloqueada(BigDecimal.ZERO).build();
        var deposito = mock(Deposito.class);
        when(deposito.getId()).thenReturn(2L);
        when(deposito.getEmpresaId()).thenReturn(1L);
        when(planos.findByEmpresaIdAndProdutoId(1L, 5L)).thenReturn(Optional.of(plano));
        when(saldos.buscarParaAtualizar(5L, 2L)).thenReturn(Optional.of(saldo));
        when(bloqueios.save(any())).thenAnswer(i -> i.getArgument(0));
        var service = new QuarentenaQualidadeService(planos, mock(InspecaoQualidadeRepository.class), bloqueios, saldos);

        service.depoisDoMovimento(entrada(OrigemMovimentoEstoque.COMPRA), deposito);
        assertEquals(BigDecimal.ZERO, saldo.getQuantidadeBloqueada());

        service.depoisDoMovimento(entrada(OrigemMovimentoEstoque.PRODUCAO_ENTRADA), deposito);
        assertEquals(new BigDecimal("3"), saldo.getQuantidadeBloqueada());
    }

    @Test
    void calculaAmostraEExigeChecklistCompleto() {
        assertEquals(new BigDecimal("2"), QuarentenaQualidadeService.amostra(new BigDecimal("15"), BigDecimal.TEN));
        assertThrows(BusinessException.class,
                () -> InspecaoQualidadeService.resultadoChecklist("cor\npeso", List.of(true, false), true));
        assertEquals("OK - cor\nNÃO CONFORME - peso",
                InspecaoQualidadeService.resultadoChecklist("cor\npeso", List.of(true, false), false));
    }

    private static EstoqueMovimentoRequest entrada(OrigemMovimentoEstoque origem) {
        return new EstoqueMovimentoRequest(5L, 2L, null, null, TipoMovimentoEstoque.ENTRADA, null, new BigDecimal("3"), null,
                origem, 7L, null, null);
    }
}
