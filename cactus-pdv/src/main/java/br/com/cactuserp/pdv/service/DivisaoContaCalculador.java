package br.com.cactuserp.pdv.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Aritmética pura da divisão de conta (sem banco): centavos nunca somem nem sobram — a soma das partes é sempre
 * exatamente o total.
 */
public final class DivisaoContaCalculador {

    private static final BigDecimal CEM = new BigDecimal("100");

    private DivisaoContaCalculador() {
    }

    /** Taxa de serviço: {@code base × percentual%}, arredondada a 2 casas (HALF_UP). */
    public static BigDecimal taxaServico(BigDecimal base, BigDecimal percentual) {
        if (base == null || percentual == null || base.signum() <= 0 || percentual.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return base.multiply(percentual).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    /**
     * Divide {@code total} em {@code n} partes iguais; o resto de centavos vai de 1 em 1 para as primeiras partes
     * (ex.: 100,00 / 3 → 33,34 + 33,33 + 33,33).
     */
    public static List<BigDecimal> partesIguais(BigDecimal total, int n) {
        if (n < 1) {
            throw new IllegalArgumentException("Número de pessoas deve ser pelo menos 1.");
        }
        if (total == null || total.signum() <= 0) {
            throw new IllegalArgumentException("Não há valor a dividir.");
        }
        long centavos = total.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
        if (centavos < n) {
            throw new IllegalArgumentException("Valor pequeno demais para dividir em " + n + " partes.");
        }
        long base = centavos / n;
        long resto = centavos % n;
        List<BigDecimal> partes = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            long c = base + (i < resto ? 1 : 0);
            partes.add(BigDecimal.valueOf(c, 2));
        }
        return partes;
    }

    /**
     * Rateia {@code valor} proporcionalmente aos {@code pesos}; a última posição absorve a diferença de
     * arredondamento (a soma bate exatamente com {@code valor}).
     */
    public static List<BigDecimal> ratearProporcional(BigDecimal valor, List<BigDecimal> pesos) {
        BigDecimal soma = pesos.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal> out = new ArrayList<>(pesos.size());
        BigDecimal acumulado = BigDecimal.ZERO;
        for (int i = 0; i < pesos.size(); i++) {
            BigDecimal parte;
            if (i == pesos.size() - 1) {
                parte = valor.subtract(acumulado);
            } else if (soma.signum() == 0) {
                parte = BigDecimal.ZERO;
            } else {
                parte = valor.multiply(pesos.get(i)).divide(soma, 2, RoundingMode.HALF_UP);
            }
            parte = parte.setScale(2, RoundingMode.HALF_UP);
            out.add(parte);
            acumulado = acumulado.add(parte);
        }
        return out;
    }

    /** Troco de uma parte: {@code recebido − valor}; recebido menor que o valor é erro. */
    public static BigDecimal troco(BigDecimal valorParte, BigDecimal recebido) {
        if (recebido == null || recebido.compareTo(valorParte) < 0) {
            throw new IllegalArgumentException("Valor recebido menor que o valor da parte.");
        }
        return recebido.subtract(valorParte).setScale(2, RoundingMode.HALF_UP);
    }
}
