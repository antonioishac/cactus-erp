package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PrevisaoRupturaTest {

    private final LocalDate hoje = LocalDate.of(2026, 12, 28); // segunda-feira

    @Test
    void usaODiaDaSemana() {
        Map<LocalDate, BigDecimal> consumo = new HashMap<>();
        for (int i = 1; i <= 12; i++) {
            consumo.put(hoje.minusWeeks(i).plusDays(5), BigDecimal.TEN); // só aos sábados
        }
        var previsao = PrevisaoRuptura.prever(1L, new BigDecimal("15"), consumo, hoje.minusDays(84), hoje,
                Set.of(), BigDecimal.ZERO, null);
        assertThat(previsao.dataRuptura()).isEqualTo(hoje.plusDays(12)); // segundo sábado
        assertThat(previsao.confianca()).isEqualTo("MEDIA");
    }

    @Test
    void diasEmFaltaNaoContamComoVendaZero() {
        // vendeu 2 por dia até zerar há 14 dias; ficou zerado; chegaram 10 hoje
        Map<LocalDate, BigDecimal> consumo = new HashMap<>();
        Map<LocalDate, BigDecimal> variacao = new HashMap<>();
        for (int i = 15; i <= 42; i++) {
            consumo.put(hoje.minusDays(i), new BigDecimal("2"));
            variacao.put(hoje.minusDays(i), new BigDecimal("-2"));
        }
        variacao.put(hoje, BigDecimal.TEN);
        LocalDate inicio = hoje.minusDays(42);
        var falta = PrevisaoRuptura.diasEmFalta(BigDecimal.TEN, variacao, consumo, inicio, hoje);
        assertThat(falta).hasSize(14);
        var previsao = PrevisaoRuptura.prever(1L, BigDecimal.TEN, consumo, inicio, hoje, falta, BigDecimal.ZERO, null);
        assertThat(previsao.diasAteRuptura()).isEqualTo(5);
        assertThat(previsao.diasObservados()).isEqualTo(28);
    }

    @Test
    void pedidoEmAbertoAdiaARupturaSeChegarATempo() {
        Map<LocalDate, BigDecimal> consumo = new HashMap<>();
        for (int i = 1; i <= 28; i++) {
            consumo.put(hoje.minusDays(i), BigDecimal.ONE);
        }
        LocalDate inicio = hoje.minusDays(28);
        var aTempo = PrevisaoRuptura.prever(1L, new BigDecimal("5"), consumo, inicio, hoje, Set.of(),
                BigDecimal.TEN, hoje.plusDays(3));
        assertThat(aTempo.diasAteRuptura()).isEqualTo(15);
        var tarde = PrevisaoRuptura.prever(1L, new BigDecimal("5"), consumo, inicio, hoje, Set.of(),
                BigDecimal.TEN, hoje.plusDays(20));
        assertThat(tarde.diasAteRuptura()).isEqualTo(5);
    }

    @Test
    void naoInventaSemHistorico() {
        var previsao = PrevisaoRuptura.prever(1L, BigDecimal.ONE, Map.of(hoje.minusDays(1), BigDecimal.TEN),
                hoje.minusDays(3), hoje, Set.of(), BigDecimal.ZERO, null);
        assertThat(previsao.confianca()).isEqualTo("INSUFICIENTE");
        assertThat(previsao.diasAteRuptura()).isNull();
    }
}
