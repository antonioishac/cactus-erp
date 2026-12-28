package br.com.cactusdigital.erp.contabilidade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.TipoContaContabil;
import br.com.cactusdigital.erp.contabilidade.repository.PartidaContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.PlanoContaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DreServiceTest {

    @Test
    void calculaResultadoEComparaComOMesAnterior() {
        var partidas = mock(PartidaContabilRepository.class);
        var contas = mock(PlanoContaRepository.class);
        PlanoConta vendas = PlanoConta.builder().id(1L).codigo("3.1").nome("Vendas").tipo(TipoContaContabil.RECEITA).build();
        PlanoConta aluguel = PlanoConta.builder().id(2L).codigo("4.1").nome("Aluguel").tipo(TipoContaContabil.DESPESA).build();
        when(contas.findByEmpresaIdOrderByCodigoAsc(7L)).thenReturn(List.of(vendas, aluguel));
        when(partidas.somarDebitoCredito(7L, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31))).thenReturn(List.of(
                new Object[] {1L, new BigDecimal("100"), new BigDecimal("1000")},
                new Object[] {2L, new BigDecimal("300"), BigDecimal.ZERO}));
        when(partidas.somarDebitoCredito(7L, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28))).thenReturn(List.<Object[]>of(
                new Object[] {1L, BigDecimal.ZERO, new BigDecimal("500")}));

        var dre = new DreService(partidas, contas).gerar(7L, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31));

        assertThat(dre.totalReceitas()).isEqualByComparingTo("900");
        assertThat(dre.totalDespesas()).isEqualByComparingTo("300");
        assertThat(dre.resultado()).isEqualByComparingTo("600");
        assertThat(dre.resultadoAnterior()).isEqualByComparingTo("500");
    }
}
