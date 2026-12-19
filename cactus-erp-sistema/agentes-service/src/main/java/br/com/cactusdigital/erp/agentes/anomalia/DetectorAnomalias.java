package br.com.cactusdigital.erp.agentes.anomalia;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Estatística pura (sem IA) do faturamento diário: a detecção é determinística e auditável; o modelo só redige a
 * explicação. Um dia é atípico quando foge da média dos dias anteriores por pelo menos {@link #Z_MINIMO} desvios-padrão E
 * por pelo menos {@link #DESVIO_RELATIVO_MINIMO} da média (evita alarme em loja de movimento muito regular).
 */
public final class DetectorAnomalias {

    static final double Z_MINIMO = 2.5;
    static final double DESVIO_RELATIVO_MINIMO = 0.30;
    static final int MIN_DIAS_BASE = 14;

    private DetectorAnomalias() {
    }

    public record Anomalia(LocalDate dia, BigDecimal valor, BigDecimal media, double z, double desvioRelativo, boolean queda) {

        /** Confiança de que o dia é mesmo atípico: cresce com o z, nunca chega a 1. */
        public BigDecimal confianca() {
            double c = Math.min(0.95, 0.5 + z / 10.0);
            return BigDecimal.valueOf(c).setScale(2, RoundingMode.HALF_UP);
        }
    }

    /**
     * @param valores faturamento líquido por dia (dia sem venda = 0, presente no mapa)
     * @param janela  os dias a avaliar; todos os dias ANTERIORES à janela formam a base de comparação
     */
    public static List<Anomalia> detectar(Map<LocalDate, BigDecimal> valores, List<LocalDate> janela) {
        List<Anomalia> achadas = new ArrayList<>();
        if (janela.isEmpty()) {
            return achadas;
        }
        LocalDate inicioJanela = janela.stream().min(LocalDate::compareTo).orElseThrow();
        double[] base = valores.entrySet().stream().filter(e -> e.getKey().isBefore(inicioJanela))
                .mapToDouble(e -> e.getValue().doubleValue()).toArray();
        if (base.length < MIN_DIAS_BASE) {
            return achadas;
        }
        double media = media(base);
        double desvio = desvioPadrao(base, media);
        if (media <= 0 || desvio <= 0) {
            return achadas;
        }
        for (LocalDate dia : janela) {
            BigDecimal valor = valores.get(dia);
            if (valor == null) {
                continue;
            }
            double z = (valor.doubleValue() - media) / desvio;
            double relativo = (valor.doubleValue() - media) / media;
            if (Math.abs(z) >= Z_MINIMO && Math.abs(relativo) >= DESVIO_RELATIVO_MINIMO) {
                achadas.add(new Anomalia(dia, valor.setScale(2, RoundingMode.HALF_UP),
                        BigDecimal.valueOf(media).setScale(2, RoundingMode.HALF_UP), Math.abs(z), relativo, z < 0));
            }
        }
        return achadas;
    }

    private static double media(double[] v) {
        double soma = 0;
        for (double x : v) {
            soma += x;
        }
        return soma / v.length;
    }

    private static double desvioPadrao(double[] v, double media) {
        double soma = 0;
        for (double x : v) {
            soma += (x - media) * (x - media);
        }
        return Math.sqrt(soma / (v.length - 1));
    }
}
