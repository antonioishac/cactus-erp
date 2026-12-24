package br.com.cactusdigital.erp.producao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CalculoPrecoTest {

    private static BigDecimal n(String v) {
        return new BigDecimal(v);
    }

    @Test
    void markupDivisorEMargemSaoInversos() {
        BigDecimal preco = CalculoPreco.sugerido(n("6"), n("20"), n("20"));
        assertThat(preco).isEqualByComparingTo("10.00");
        assertThat(CalculoPreco.margem(preco, n("6"), n("20"))).isEqualByComparingTo("20.00");
    }

    @Test
    void somaDeCemPorCentoOuMaisERecusada() {
        assertThat(CalculoPreco.somaValida(n("50"), n("49.9999"))).isTrue();
        assertThat(CalculoPreco.somaValida(n("50"), n("50"))).isFalse();
        assertThatThrownBy(() -> CalculoPreco.sugerido(n("1"), n("80"), n("20"))).isInstanceOf(IllegalArgumentException.class);
    }
}
