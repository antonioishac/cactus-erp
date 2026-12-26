package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PrevisaoRupturaTest {

    private final LocalDate hoje = LocalDate.of(2026, 12, 28); // segunda-feira

    @Test
    void usaODiaDaSemana() {
        Map<LocalDate, BigDecimal> consumo = new HashMap<>();
        for (int i = 1; i <= 12; i++) {
            consumo.put(hoje.minusWeeks(i).plusDays(5), BigDecimal.TEN); // só aos sábados
        }
        var previsao = PrevisaoRuptura.prever(1L, new BigDecimal("15"), consumo, hoje.minusDays(84), hoje);
        assertThat(previsao.dataRuptura()).isEqualTo(hoje.plusDays(12)); // segundo sábado
        assertThat(previsao.confianca()).isEqualTo("MEDIA");
    }

    @Test
    void naoInventaSemHistorico() {
        var previsao = PrevisaoRuptura.prever(1L, BigDecimal.ONE, Map.of(hoje.minusDays(1), BigDecimal.TEN),
                hoje.minusDays(3), hoje);
        assertThat(previsao.confianca()).isEqualTo("INSUFICIENTE");
        assertThat(previsao.diasAteRuptura()).isNull();
    }
}
