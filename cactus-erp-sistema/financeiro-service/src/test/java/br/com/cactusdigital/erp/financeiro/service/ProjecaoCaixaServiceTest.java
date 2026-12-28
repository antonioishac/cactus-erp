package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.financeiro.entity.ContaBancaria;
import br.com.cactusdigital.erp.financeiro.entity.ContaPagar;
import br.com.cactusdigital.erp.financeiro.entity.ContaReceber;
import br.com.cactusdigital.erp.financeiro.repository.ContaBancariaRepository;
import br.com.cactusdigital.erp.financeiro.repository.ContaPagarRepository;
import br.com.cactusdigital.erp.financeiro.repository.ContaReceberRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProjecaoCaixaServiceTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 3, 10);

    @Test
    void vencidoAPagarEntraHojeEVencidoAReceberFicaDeFora() {
        var contas = mock(ContaBancariaRepository.class);
        var receber = mock(ContaReceberRepository.class);
        var pagar = mock(ContaPagarRepository.class);
        when(contas.findByEmpresaIdAndAtivoTrue(1L)).thenReturn(List.of(
                ContaBancaria.builder().saldoAtual(new BigDecimal("100")).build()));
        when(receber.findByEmpresaIdAndDataVencimentoBetweenAndSituacaoIn(eq(1L), any(), any(), any())).thenReturn(List.of(
                ContaReceber.builder().dataVencimento(HOJE.minusDays(5)).valorSaldo(new BigDecimal("999")).build(),
                ContaReceber.builder().dataVencimento(HOJE.plusDays(10)).valorSaldo(new BigDecimal("200")).build()));
        when(pagar.findByEmpresaIdAndDataVencimentoBetweenAndSituacaoIn(eq(1L), any(), any(), any())).thenReturn(List.of(
                ContaPagar.builder().dataVencimento(HOJE.minusDays(1)).valorSaldo(new BigDecimal("150")).build()));

        var projecao = new ProjecaoCaixaService(contas, receber, pagar).projetar(1L, HOJE, 30, false);

        assertThat(projecao.vencidoAReceber()).isEqualByComparingTo("999");
        assertThat(projecao.primeiraDataNegativa()).isEqualTo(HOJE);
        assertThat(projecao.menorSaldo()).isEqualByComparingTo("-50");
        assertThat(projecao.saldoFinal()).isEqualByComparingTo("150");
    }
}
