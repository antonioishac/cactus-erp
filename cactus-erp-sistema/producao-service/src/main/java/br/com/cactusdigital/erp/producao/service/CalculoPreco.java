package br.com.cactusdigital.erp.producao.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Markup divisor: preço = custo ÷ (1 − (impostos + taxas + despesas + lucro)). */
public final class CalculoPreco {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private CalculoPreco() {
    }

    public static BigDecimal sugerido(BigDecimal custo, BigDecimal deducoesPercentual, BigDecimal lucroPercentual) {
        BigDecimal divisor = BigDecimal.ONE.subtract(deducoesPercentual.add(lucroPercentual).movePointLeft(2));
        if (divisor.signum() <= 0) {
            throw new IllegalArgumentException("Percentuais somam 100% ou mais");
        }
        return custo.divide(divisor, 2, RoundingMode.HALF_UP);
    }

    /** (preço − custo) ÷ preço − deduções, em %. */
    public static BigDecimal margem(BigDecimal preco, BigDecimal custo, BigDecimal deducoesPercentual) {
        return preco.subtract(custo).multiply(CEM).divide(preco, MathContext.DECIMAL64)
                .subtract(deducoesPercentual).setScale(2, RoundingMode.HALF_UP);
    }

    public static boolean somaValida(BigDecimal... percentuais) {
        BigDecimal soma = BigDecimal.ZERO;
        for (BigDecimal p : percentuais) {
            soma = soma.add(p);
        }
        return soma.compareTo(CEM) < 0;
    }
}
