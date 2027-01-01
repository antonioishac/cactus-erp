package br.com.cactusdigital.erp.common.text;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reais: arredondamento a centavos (título com fração de centavo nunca quita) e texto para pessoas. */
public final class Moeda {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private Moeda() {
    }

    public static String reais(BigDecimal valor) {
        return "R$ " + String.format(PT_BR, "%,.2f", valor);
    }

    /** {@code null} continua {@code null}. */
    public static BigDecimal centavos(BigDecimal valor) {
        return valor == null ? null : valor.setScale(2, RoundingMode.HALF_UP);
    }

    /** Divide em parcelas de centavos inteiros; a última absorve o resto. */
    public static List<BigDecimal> dividir(BigDecimal total, int quantidade) {
        BigDecimal cheio = centavos(total);
        BigDecimal parcela = cheio.divide(BigDecimal.valueOf(quantidade), 2, RoundingMode.DOWN);
        List<BigDecimal> parcelas = new ArrayList<>();
        for (int i = 1; i < quantidade; i++) {
            parcelas.add(parcela);
        }
        parcelas.add(cheio.subtract(parcela.multiply(BigDecimal.valueOf(quantidade - 1L))));
        return parcelas;
    }

    /** Parcelas já divididas com mais casas: arredonda cada uma sem perder centavo na soma. */
    public static List<BigDecimal> arredondar(List<BigDecimal> parcelas) {
        BigDecimal restante = centavos(parcelas.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        List<BigDecimal> saida = new ArrayList<>();
        for (int i = 0; i < parcelas.size(); i++) {
            BigDecimal valor = i == parcelas.size() - 1 ? restante : centavos(parcelas.get(i));
            saida.add(valor);
            restante = restante.subtract(valor);
        }
        return saida;
    }
}
