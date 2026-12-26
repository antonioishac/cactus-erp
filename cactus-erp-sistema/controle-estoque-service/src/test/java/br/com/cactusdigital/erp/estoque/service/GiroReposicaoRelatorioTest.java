package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class GiroReposicaoRelatorioTest {

    @Test
    void classificaAbcPeloValorAcumulado() {
        assertThat(GiroReposicaoRelatorio.abc(Map.of(1L, bd(90), 2L, bd(7), 3L, bd(3), 4L, bd(0))))
                .containsEntry(1L, "A").containsEntry(2L, "B").containsEntry(3L, "C").containsEntry(4L, "C");
    }

    @Test
    void classificaXyzPelaVariacaoSemanal() {
        assertThat(GiroReposicaoRelatorio.xyz(new BigDecimal[] {bd(5), bd(5), bd(5), bd(5)})).isEqualTo("X");
        assertThat(GiroReposicaoRelatorio.xyz(new BigDecimal[] {bd(20), null, null, null})).isEqualTo("Z");
        assertThat(GiroReposicaoRelatorio.xyz(new BigDecimal[] {bd(1), bd(1)})).isNull();
    }

    private static BigDecimal bd(int valor) {
        return BigDecimal.valueOf(valor);
    }
}
