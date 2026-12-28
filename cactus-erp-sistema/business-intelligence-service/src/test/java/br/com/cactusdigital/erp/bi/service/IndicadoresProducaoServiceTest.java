package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class IndicadoresProducaoServiceTest {

    @Test
    void custoOcultoPeloProdutorViraZeroNaSoma() {
        var soma = IndicadoresProducaoService.somar(List.of(
                new IndicadoresProducaoService.Linha(7L, BigDecimal.TEN, BigDecimal.ONE, null, null, null))).get(7L);

        assertThat(soma.boa()).isEqualByComparingTo("10");
        assertThat(soma.refugo()).isEqualByComparingTo("1");
        assertThat(soma.real()).isEqualByComparingTo("0");
    }
}
