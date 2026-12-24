package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PontoReposicaoServiceTest {

    private static BigDecimal n(int v) {
        return BigDecimal.valueOf(v);
    }

    @Test
    void sugereAteOMaximoOuAteOPonto() {
        assertThat(PontoReposicaoService.sugerir(n(3), n(5), n(20))).isEqualByComparingTo(n(17));
        assertThat(PontoReposicaoService.sugerir(n(3), n(5), null)).isEqualByComparingTo(n(2));
        assertThat(PontoReposicaoService.sugerir(n(6), n(5), n(20))).isNull();
        assertThat(PontoReposicaoService.sugerir(n(5), n(5), null)).isNull();
        assertThat(PontoReposicaoService.sugerir(n(0), null, n(20))).isNull();
    }
}
