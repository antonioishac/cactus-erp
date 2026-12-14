package br.com.cactusdigital.erp.common.text;

import java.math.BigDecimal;
import java.util.Locale;

/** Valor em reais para textos lidos por pessoas (mensagens e e-mails). */
public final class Moeda {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private Moeda() {
    }

    public static String reais(BigDecimal valor) {
        return "R$ " + String.format(PT_BR, "%,.2f", valor);
    }
}
