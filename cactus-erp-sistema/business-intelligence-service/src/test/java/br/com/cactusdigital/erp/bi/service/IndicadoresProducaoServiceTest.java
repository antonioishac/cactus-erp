package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class IndicadoresProducaoServiceTest {

    @Test
    void somaSoApontamentosConcluidosDoPeriodo() {
        var ordem = new IndicadoresProducaoService.Ordem(1L, 7L, BigDecimal.TEN, BigDecimal.ONE,
                List.of(apontamento("CONCLUIDO", "2026-12-02T00:00:00Z"), apontamento("ESTORNADO", "2026-12-02T00:00:00Z"),
                        apontamento("CONCLUIDO", "2026-11-30T00:00:00Z")),
                new IndicadoresProducaoService.Custo(BigDecimal.valueOf(2)));

        var soma = IndicadoresProducaoService.somar(List.of(ordem), Instant.parse("2026-12-01T00:00:00Z")).get(7L);

        assertThat(soma.boa()).isEqualByComparingTo("10");
        assertThat(soma.refugo()).isEqualByComparingTo("1");
        assertThat(soma.real()).isEqualByComparingTo("25");
        assertThat(soma.previsto()).isEqualByComparingTo("20");
    }

    private static IndicadoresProducaoService.Apontamento apontamento(String situacao, String data) {
        return new IndicadoresProducaoService.Apontamento(BigDecimal.TEN, BigDecimal.ONE, BigDecimal.valueOf(20),
                BigDecimal.valueOf(5), situacao, Instant.parse(data));
    }
}
