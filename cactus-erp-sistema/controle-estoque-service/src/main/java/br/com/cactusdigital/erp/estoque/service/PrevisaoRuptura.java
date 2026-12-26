package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.dto.PrevisaoRupturaResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.Map;

/**
 * Média de consumo por dia da semana, projetada sobre o disponível. Não há sazonalidade anual nem
 * tendência, e dias em que o produto esteve em falta puxam a média para baixo.
 */
final class PrevisaoRuptura {

    static final int HORIZONTE_DIAS = 180;

    private PrevisaoRuptura() {
    }

    /**
     * @param consumo consumo líquido por dia, só dias anteriores a {@code hoje}
     * @param inicio  primeiro dia observável (início da janela ou primeiro movimento do produto)
     */
    static PrevisaoRupturaResponse prever(Long produtoId, BigDecimal disponivel, Map<LocalDate, BigDecimal> consumo,
            LocalDate inicio, LocalDate hoje) {
        int observados = (int) Math.max(0, ChronoUnit.DAYS.between(inicio, hoje));
        int comVenda = 0;
        BigDecimal total = BigDecimal.ZERO;
        Map<DayOfWeek, BigDecimal> soma = new EnumMap<>(DayOfWeek.class);
        Map<DayOfWeek, Integer> dias = new EnumMap<>(DayOfWeek.class);
        for (LocalDate dia = inicio; dia.isBefore(hoje); dia = dia.plusDays(1)) {
            BigDecimal quantidade = consumo.getOrDefault(dia, BigDecimal.ZERO).max(BigDecimal.ZERO);
            if (quantidade.signum() > 0) {
                comVenda++;
            }
            total = total.add(quantidade);
            soma.merge(dia.getDayOfWeek(), quantidade, BigDecimal::add);
            dias.merge(dia.getDayOfWeek(), 1, Integer::sum);
        }
        if (observados < 14 || comVenda < 4) {
            return new PrevisaoRupturaResponse(produtoId, null, null, "INSUFICIENTE", observados, comVenda);
        }
        String confianca = observados >= 56 && comVenda >= 12 && comVenda * 10 >= observados * 3 ? "ALTA"
                : observados >= 28 && comVenda >= 8 ? "MEDIA" : "BAIXA";
        // com menos de 4 semanas há amostras de menos para separar por dia da semana
        boolean porDiaDaSemana = observados >= 28;
        BigDecimal media = total.divide(BigDecimal.valueOf(observados), 6, RoundingMode.HALF_UP);
        BigDecimal saldo = disponivel.max(BigDecimal.ZERO);
        BigDecimal acumulado = BigDecimal.ZERO;
        for (int n = 0; n <= HORIZONTE_DIAS; n++) {
            LocalDate dia = hoje.plusDays(n);
            DayOfWeek semana = dia.getDayOfWeek();
            acumulado = acumulado.add(porDiaDaSemana
                    ? soma.get(semana).divide(BigDecimal.valueOf(dias.get(semana)), 6, RoundingMode.HALF_UP)
                    : media);
            if (saldo.signum() == 0 || acumulado.compareTo(saldo) > 0) {
                return new PrevisaoRupturaResponse(produtoId, n, dia, confianca, observados, comVenda);
            }
        }
        return new PrevisaoRupturaResponse(produtoId, null, null, confianca, observados, comVenda);
    }
}
