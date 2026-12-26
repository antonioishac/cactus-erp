package br.com.cactusdigital.erp.producao.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CalculoMrpTest {

    private static BigDecimal n(int v) {
        return BigDecimal.valueOf(v);
    }

    @Test
    void explodeNiveisNetandoInsumoCompartilhadoUmaVez() {
        // 1 = 2x(2) + 1x(3); 2 = 4x(3)
        var fichas = Map.of(
                1L, new CalculoMrp.Ficha(10L, n(1), Map.of(2L, n(2), 3L, n(1)), true),
                2L, new CalculoMrp.Ficha(20L, n(1), Map.of(3L, n(4)), true));

        var linhas = CalculoMrp.calcular(Map.of(1L, n(10)), Map.of(), Map.of(2L, n(5), 3L, n(20)),
                Map.of(2L, n(3)), Map.of(3L, n(8)), fichas);

        assertThat(linhas).extracting(CalculoMrp.Linha::produtoId).containsExactly(1L, 2L, 3L);
        assertThat(linhas).extracting(l -> l.necessidade().intValue()).containsExactly(10, 12, 30);
        assertThat(linhas.get(2).fichaId()).isNull();
    }
}
