package br.com.cactusdigital.erp.loja.pagamento.cartao;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Parcelamento do cartão: até {@code semJuros} parcelas sem acréscimo; acima disso a Tabela Price
 * ({@code PMT = PV·i / (1 − (1+i)^−n)}) com juros mensais compostos. Respeita a parcela mínima e o máximo da loja.
 * O total cobrado é sempre {@code parcela × n} (o que o comprador vê na fatura), e os juros são a diferença para o valor.
 */
public final class Parcelamento {

    private Parcelamento() {
    }

    public record Opcao(int parcelas, BigDecimal valorParcela, BigDecimal total, BigDecimal juros, boolean semJuros) {
    }

    public static List<Opcao> opcoes(BigDecimal valor, int max, int semJuros, BigDecimal jurosMensalPercent,
            BigDecimal parcelaMinima) {
        List<Opcao> opcoes = new ArrayList<>();
        for (int n = 1; n <= Math.max(1, max); n++) {
            Opcao o = calcular(valor, n, semJuros, jurosMensalPercent);
            if (n > 1 && o.valorParcela().compareTo(parcelaMinima) < 0) {
                break;
            }
            opcoes.add(o);
        }
        return opcoes;
    }

    public static Opcao calcular(BigDecimal valor, int parcelas, int semJuros, BigDecimal jurosMensalPercent) {
        if (parcelas <= 1 || parcelas <= semJuros || jurosMensalPercent.signum() <= 0) {
            BigDecimal parcela = valor.divide(BigDecimal.valueOf(Math.max(parcelas, 1)), 2, RoundingMode.HALF_UP);
            return new Opcao(Math.max(parcelas, 1), parcela, valor, BigDecimal.ZERO.setScale(2), true);
        }
        MathContext mc = new MathContext(20);
        BigDecimal i = jurosMensalPercent.divide(BigDecimal.valueOf(100), mc);
        BigDecimal fator = BigDecimal.ONE.add(i).pow(parcelas, mc);
        // PMT = PV * i * (1+i)^n / ((1+i)^n - 1)
        BigDecimal pmt = valor.multiply(i, mc).multiply(fator, mc).divide(fator.subtract(BigDecimal.ONE), mc)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = pmt.multiply(BigDecimal.valueOf(parcelas));
        return new Opcao(parcelas, pmt, total, total.subtract(valor), false);
    }
}
