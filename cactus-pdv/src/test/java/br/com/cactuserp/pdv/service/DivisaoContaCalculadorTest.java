package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.ContaAbertaParte;
import br.com.cactuserp.pdv.entity.ModoDivisaoConta;
import br.com.cactuserp.pdv.entity.SituacaoItemConta;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class DivisaoContaCalculadorTest {

    private static BigDecimal soma(List<BigDecimal> l) {
        return l.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void taxaDeServicoDezPorCento() {
        assertThat(DivisaoContaCalculador.taxaServico(new BigDecimal("123.45"), new BigDecimal("10")))
                .isEqualByComparingTo("12.35"); // 12,345 -> HALF_UP
        assertThat(DivisaoContaCalculador.taxaServico(new BigDecimal("100"), BigDecimal.ZERO)).isEqualByComparingTo("0");
    }

    @Test
    void partesIguaisDistribuemRestoDeCentavos() {
        List<BigDecimal> p = DivisaoContaCalculador.partesIguais(new BigDecimal("100.00"), 3);
        assertThat(p).containsExactly(new BigDecimal("33.34"), new BigDecimal("33.33"), new BigDecimal("33.33"));
        assertThat(soma(p)).isEqualByComparingTo("100.00");
    }

    @Test
    void partesIguaisSempreSomamOTotal() {
        for (int n = 1; n <= 13; n++) {
            for (String total : new String[] {"0.07", "10.00", "99.99", "1234.56", "0.13"}) {
                if (new BigDecimal(total).movePointRight(2).intValue() < n) continue;
                assertThat(soma(DivisaoContaCalculador.partesIguais(new BigDecimal(total), n)))
                        .as("%s / %d", total, n).isEqualByComparingTo(total);
            }
        }
    }

    @Test
    void partesIguaisRecusaEntradaInvalida() {
        assertThatThrownBy(() -> DivisaoContaCalculador.partesIguais(new BigDecimal("10"), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DivisaoContaCalculador.partesIguais(BigDecimal.ZERO, 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DivisaoContaCalculador.partesIguais(new BigDecimal("0.01"), 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rateioProporcionalUltimaAbsorveDiferenca() {
        List<BigDecimal> r = DivisaoContaCalculador.ratearProporcional(new BigDecimal("10.00"),
                List.of(new BigDecimal("1"), new BigDecimal("1"), new BigDecimal("1")));
        assertThat(soma(r)).isEqualByComparingTo("10.00");
        assertThat(r.get(0)).isEqualByComparingTo("3.33");
        assertThat(r.get(2)).isEqualByComparingTo("3.34");
    }

    @Test
    void trocoPorParte() {
        assertThat(DivisaoContaCalculador.troco(new BigDecimal("33.34"), new BigDecimal("50")))
                .isEqualByComparingTo("16.66");
        assertThatThrownBy(() -> DivisaoContaCalculador.troco(new BigDecimal("33.34"), new BigDecimal("30")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void preContaListaItensAtivosTaxaETotal() {
        ContaAberta c = new ContaAberta();
        c.setCodigoComanda("C7");
        c.setAplicaTaxaServico("S");
        c.setTaxaServicoPercentual(new BigDecimal("10"));
        c.setValorTaxaServico(new BigDecimal("3.00"));
        c.setValorTotal(new BigDecimal("33.00"));
        ContaAbertaItem a = new ContaAbertaItem();
        a.setDescricao("Cerveja");
        a.setQuantidade(new BigDecimal("2"));
        a.setValorTotal(new BigDecimal("30.00"));
        a.setSituacao(SituacaoItemConta.A);
        ContaAbertaItem x = new ContaAbertaItem();
        x.setDescricao("Cancelado");
        x.setQuantidade(BigDecimal.ONE);
        x.setValorTotal(new BigDecimal("99.00"));
        x.setSituacao(SituacaoItemConta.C);
        c.getItens().add(a);
        c.getItens().add(x);
        ContaAbertaParte p = new ContaAbertaParte();
        p.setNumero(1);
        p.setModo(ModoDivisaoConta.E);
        p.setRotulo("Pessoa 1");
        p.setValorTotal(new BigDecimal("16.50"));
        String txt = String.join("\n", PreContaFormatter.linhas(c, List.of(p), "Bar do Zé"));
        assertThat(txt).contains("Comanda C7", "2 x Cerveja", "Taxa de servico 10%", "R$ 33,00", "Pessoa 1")
                .doesNotContain("Cancelado");
        assertThat(txt.lines()).allMatch(l -> l.length() <= PreContaFormatter.COLUNAS);
    }
}
