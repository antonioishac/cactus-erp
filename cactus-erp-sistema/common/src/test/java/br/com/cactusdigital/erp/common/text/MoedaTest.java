package br.com.cactusdigital.erp.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MoedaTest {

    @Test
    void arredondaACentavos() {
        assertThat(Moeda.centavos(new BigDecimal("13.991"))).isEqualByComparingTo("13.99");
        assertThat(Moeda.centavos(new BigDecimal("0.995"))).isEqualByComparingTo("1.00");
        assertThat(Moeda.centavos(null)).isNull();
    }

    @Test
    void divideEmCentavosSemPerderResto() {
        assertThat(Moeda.dividir(new BigDecimal("22.982"), 3))
                .extracting(BigDecimal::toPlainString).containsExactly("7.66", "7.66", "7.66");
        assertThat(Moeda.dividir(new BigDecimal("100"), 3))
                .extracting(BigDecimal::toPlainString).containsExactly("33.33", "33.33", "33.34");
    }

    @Test
    void arredondaParcelasMantendoASoma() {
        var saida = Moeda.arredondar(List.of(new BigDecimal("33.333333"), new BigDecimal("33.333333"),
                new BigDecimal("33.333334")));
        assertThat(saida).extracting(BigDecimal::toPlainString).containsExactly("33.33", "33.33", "33.34");
    }
}
