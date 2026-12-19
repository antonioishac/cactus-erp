package br.com.cactusdigital.erp.agentes.anomalia;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DetectorAnomaliasTest {

    static final LocalDate FIM = LocalDate.of(2026, 12, 18);

    /** 30 dias de base entre 950 e 1050 e uma janela de 7 dias com os valores dados (do mais antigo ao mais recente). */
    private static Map<LocalDate, BigDecimal> serie(double... janela) {
        Map<LocalDate, BigDecimal> v = new HashMap<>();
        for (int i = 0; i < 30; i++) {
            v.put(FIM.minusDays(36 - i), BigDecimal.valueOf(1000 + ((i % 3) - 1) * 50));
        }
        for (int i = 0; i < janela.length; i++) {
            v.put(FIM.minusDays(6 - i), BigDecimal.valueOf(janela[i]));
        }
        return v;
    }

    private static List<LocalDate> janela() {
        List<LocalDate> j = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            j.add(FIM.minusDays(i));
        }
        return j;
    }

    @Test
    void semanaNormalNaoGeraAlerta() {
        assertThat(DetectorAnomalias.detectar(serie(1000, 980, 1020, 1010, 990, 1040, 960), janela())).isEmpty();
    }

    @Test
    void diaSemVendaNumaLojaQueVendeTodoDiaEUmaQueda() {
        var achadas = DetectorAnomalias.detectar(serie(1000, 980, 0, 1010, 990, 1040, 960), janela());

        assertThat(achadas).hasSize(1);
        assertThat(achadas.get(0).dia()).isEqualTo(FIM.minusDays(4));
        assertThat(achadas.get(0).queda()).isTrue();
        assertThat(achadas.get(0).confianca()).isBetween(new BigDecimal("0.50"), new BigDecimal("0.95"));
    }

    @Test
    void picoMuitoAcimaDaMediaTambemEAvisado() {
        var achadas = DetectorAnomalias.detectar(serie(1000, 980, 1020, 1010, 990, 1040, 5000), janela());

        assertThat(achadas).singleElement().satisfies(a -> {
            assertThat(a.dia()).isEqualTo(FIM);
            assertThat(a.queda()).isFalse();
        });
    }

    @Test
    void poucaHistoriaNaoDaPalpite() {
        Map<LocalDate, BigDecimal> curta = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            curta.put(FIM.minusDays(16 - i), BigDecimal.valueOf(1000));
        }
        curta.put(FIM, BigDecimal.ZERO);

        assertThat(DetectorAnomalias.detectar(curta, janela())).isEmpty();
    }

    @Test
    void variacaoPequenaEmLojaMuitoRegularNaoViraAlarme() {
        Map<LocalDate, BigDecimal> v = new HashMap<>();
        for (int i = 0; i < 30; i++) {
            v.put(FIM.minusDays(36 - i), BigDecimal.valueOf(1000 + (i % 2)));
        }
        v.put(FIM, BigDecimal.valueOf(1100)); // z enorme, mas só 10% da média

        assertThat(DetectorAnomalias.detectar(v, janela())).isEmpty();
    }
}
