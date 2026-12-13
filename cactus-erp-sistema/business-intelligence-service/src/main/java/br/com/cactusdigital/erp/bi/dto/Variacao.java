package br.com.cactusdigital.erp.bi.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Variação entre dois períodos. {@code percentual} é {@code null} quando o período anterior é zero
 * (não existe percentual de crescimento sobre base zero). */
public record Variacao(BigDecimal absoluta, BigDecimal percentual) {

    public static Variacao de(BigDecimal atual, BigDecimal anterior) {
        BigDecimal absoluta = atual.subtract(anterior);
        BigDecimal percentual = anterior.signum() == 0 ? null
                : absoluta.multiply(BigDecimal.valueOf(100)).divide(anterior.abs(), 2, RoundingMode.HALF_UP);
        return new Variacao(absoluta, percentual);
    }
}
