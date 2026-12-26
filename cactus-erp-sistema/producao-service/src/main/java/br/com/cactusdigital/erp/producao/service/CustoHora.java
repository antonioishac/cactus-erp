package br.com.cactusdigital.erp.producao.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class CustoHora {

    private CustoHora() {
    }

    static BigDecimal custo(BigDecimal minutos, BigDecimal custoHora) {
        return minutos.multiply(custoHora).divide(BigDecimal.valueOf(60), 6, RoundingMode.HALF_UP);
    }
}
