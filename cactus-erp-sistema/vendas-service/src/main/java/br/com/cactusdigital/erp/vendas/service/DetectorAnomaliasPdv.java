package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.vendas.dto.AnomaliaOperadorResponse;
import br.com.cactusdigital.erp.vendas.dto.OperadorPdvResumo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Regra fixa e explicável: o operador é apontado quando tem amostra suficiente e sua taxa é pelo menos o mínimo
 * e o dobro da dos DEMAIS operadores juntos (ele fica fora da própria base de comparação). É um sinal para
 * conferir, não uma conclusão sobre a pessoa.
 */
final class DetectorAnomaliasPdv {

    private static final int VENDAS_MINIMAS = 20;
    private static final int CANCELAMENTOS_MINIMOS = 3;
    private static final BigDecimal PERCENTUAL_MINIMO = BigDecimal.valueOf(3);
    private static final BigDecimal FATOR = BigDecimal.valueOf(2);
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private DetectorAnomaliasPdv() {
    }

    static List<AnomaliaOperadorResponse> detectar(List<OperadorPdvResumo> operadores) {
        long vendas = operadores.stream().mapToLong(OperadorPdvResumo::vendas).sum();
        long canceladas = operadores.stream().mapToLong(OperadorPdvResumo::canceladas).sum();
        BigDecimal desconto = operadores.stream().map(OperadorPdvResumo::desconto).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal produtos = operadores.stream().map(OperadorPdvResumo::produtos).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<AnomaliaOperadorResponse> anomalias = new ArrayList<>();
        for (OperadorPdvResumo o : operadores) {
            if (o.vendas() < VENDAS_MINIMAS || vendas == o.vendas()) {
                continue;
            }
            if (o.canceladas() >= CANCELAMENTOS_MINIMOS) {
                comparar(anomalias, o, "CANCELAMENTO",
                        percentual(BigDecimal.valueOf(o.canceladas()), BigDecimal.valueOf(o.vendas())),
                        percentual(BigDecimal.valueOf(canceladas - o.canceladas()), BigDecimal.valueOf(vendas - o.vendas())));
            }
            comparar(anomalias, o, "DESCONTO", percentual(o.desconto(), o.produtos()),
                    percentual(desconto.subtract(o.desconto()), produtos.subtract(o.produtos())));
        }
        anomalias.sort(Comparator.comparing(AnomaliaOperadorResponse::percentualOperador).reversed());
        return anomalias;
    }

    private static void comparar(List<AnomaliaOperadorResponse> anomalias, OperadorPdvResumo o, String tipo,
            BigDecimal doOperador, BigDecimal dosDemais) {
        if (doOperador.compareTo(PERCENTUAL_MINIMO) >= 0 && doOperador.compareTo(dosDemais.multiply(FATOR)) >= 0) {
            anomalias.add(new AnomaliaOperadorResponse(o.pdvDispositivoId(), o.pdvOperadorId(), tipo, doOperador,
                    dosDemais, o.vendas(), o.canceladas()));
        }
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal total) {
        return total.signum() == 0 ? BigDecimal.ZERO : parte.multiply(CEM).divide(total, 2, RoundingMode.HALF_UP);
    }
}
