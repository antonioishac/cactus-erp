package br.com.cactusdigital.erp.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.service.CalculadoraRecebivelCartao.ParcelaCalculada;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class CalculadoraRecebivelCartaoTest {

    private final CalculadoraRecebivelCartao calc = new CalculadoraRecebivelCartao();
    private final LocalDate venda = LocalDate.of(2026, 12, 1);

    @Test
    void creditoParceladoVenceACadaTrintaDiasEUltimaParcelaAbsorveCentavos() {
        List<ParcelaCalculada> p = calc.calcular(ModalidadeRecebivel.CREDITO, new BigDecimal("100.00"), 3, venda, BigDecimal.ZERO, null);

        assertThat(p).hasSize(3);
        assertThat(p.get(0).bruto()).isEqualByComparingTo("33.33");
        assertThat(p.get(1).bruto()).isEqualByComparingTo("33.33");
        assertThat(p.get(2).bruto()).isEqualByComparingTo("33.34");
        assertThat(p.get(0).vencimento()).isEqualTo(venda.plusDays(30));
        assertThat(p.get(1).vencimento()).isEqualTo(venda.plusDays(60));
        assertThat(p.get(2).vencimento()).isEqualTo(venda.plusDays(90));
        assertThat(p.stream().map(ParcelaCalculada::bruto).reduce(BigDecimal.ZERO, BigDecimal::add)).isEqualByComparingTo("100.00");
    }

    @Test
    void taxaTotalFechaExatamenteESomaLiquidoMaisTaxaIgualAoBruto() {
        // 100,00 * 2,99% = 2,99 ; parcelas 33,33 -> 1,00 (0,9967) ; ultima absorve a diferenca
        List<ParcelaCalculada> p = calc.calcular(ModalidadeRecebivel.CREDITO, new BigDecimal("100.00"), 3, venda, new BigDecimal("2.99"), null);

        BigDecimal taxa = p.stream().map(ParcelaCalculada::taxa).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal liquido = p.stream().map(ParcelaCalculada::liquido).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(taxa).isEqualByComparingTo("2.99");
        assertThat(liquido).isEqualByComparingTo("97.01");
        p.forEach(x -> assertThat(x.bruto().subtract(x.taxa())).isEqualByComparingTo(x.liquido()));
    }

    @Test
    void taxaUsaHalfUp() {
        // 10,05 * 1,5% = 0,15075 -> 0,15 ; 10,00 * 0,25% = 0,025 -> 0,03 (HALF_UP)
        assertThat(calc.calcular(ModalidadeRecebivel.DEBITO, new BigDecimal("10.00"), null, venda, new BigDecimal("0.25"), null).get(0).taxa())
                .isEqualByComparingTo("0.03");
        assertThat(calc.calcular(ModalidadeRecebivel.DEBITO, new BigDecimal("10.05"), null, venda, new BigDecimal("1.5"), null).get(0).taxa())
                .isEqualByComparingTo("0.15");
    }

    @Test
    void debitoVenceEmDmaisUmEPixNoMesmoDia() {
        assertThat(calc.calcular(ModalidadeRecebivel.DEBITO, new BigDecimal("50"), 5, venda, null, null))
                .singleElement().satisfies(x -> assertThat(x.vencimento()).isEqualTo(venda.plusDays(1)));
        assertThat(calc.calcular(ModalidadeRecebivel.PIX, new BigDecimal("50"), 3, venda, null, null))
                .singleElement().satisfies(x -> assertThat(x.vencimento()).isEqualTo(venda));
    }

    @Test
    void prazoConfiguradoSobrescreveOPadrao() {
        assertThat(calc.calcular(ModalidadeRecebivel.PIX, new BigDecimal("50"), null, venda, null, 2).get(0).vencimento()).isEqualTo(venda.plusDays(2));
        assertThat(calc.calcular(ModalidadeRecebivel.CREDITO, new BigDecimal("50"), 2, venda, null, 28).get(1).vencimento()).isEqualTo(venda.plusDays(56));
    }

    @Test
    void creditoSemParcelasInformadasEhAVista() {
        assertThat(calc.calcular(ModalidadeRecebivel.CREDITO, new BigDecimal("80"), null, venda, null, null)).hasSize(1);
    }

    @Test
    void parcelamentoInvalidoLancaErroDeNegocio() {
        assertThatThrownBy(() -> calc.calcular(ModalidadeRecebivel.CREDITO, new BigDecimal("100"), 0, venda, null, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> calc.calcular(ModalidadeRecebivel.CREDITO, new BigDecimal("100"), 100, venda, null, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> calc.calcular(ModalidadeRecebivel.CREDITO, new BigDecimal("0.05"), 12, venda, null, null))
                .isInstanceOf(BusinessException.class);
    }
}
