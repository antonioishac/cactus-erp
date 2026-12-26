package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class IndicadoresEstoqueServiceTest {

    private static final Instant DE = Instant.parse("2026-12-01T00:00:00Z");

    @Test
    void semDadoNaoInventaNumero() {
        assertThat(IndicadoresEstoqueService.giro(BigDecimal.TEN, null)).isNull();
        assertThat(IndicadoresEstoqueService.giro(null, BigDecimal.TEN)).isNull();
        assertThat(IndicadoresEstoqueService.cobertura(BigDecimal.TEN, BigDecimal.ZERO, 30)).isNull();
        assertThat(IndicadoresEstoqueService.media(List.of())).isNull();
    }

    @Test
    void contaSoInventarioFinalizadoEPerdaDoPeriodo() {
        var item = new IndicadoresEstoqueService.Item(BigDecimal.ONE, BigDecimal.ZERO);
        var contagem = IndicadoresEstoqueService.contar(List.of(
                new IndicadoresEstoqueService.Inventario("FINALIZADO", DE, List.of(item)),
                new IndicadoresEstoqueService.Inventario("CANCELADO", DE, List.of(item))), DE);
        assertThat(contagem.itens()).isEqualTo(1);
        assertThat(contagem.certos()).isEqualTo(1);

        var perdas = IndicadoresEstoqueService.perdas(List.of(
                new IndicadoresEstoqueService.Movimento("PERDA", new BigDecimal("2"), null, DE),
                new IndicadoresEstoqueService.Movimento("PERDA", BigDecimal.ONE, BigDecimal.TEN, DE.minusSeconds(1))), DE);
        assertThat(perdas.quantidade()).isEqualByComparingTo("2");
        assertThat(perdas.valor()).isNull();
        assertThat(perdas.semCusto()).isEqualTo(1);
    }
}
