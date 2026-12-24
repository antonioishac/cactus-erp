package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;

public record SimulacaoResponse(CustoResponse atual, CustoResponse simulado, BigDecimal variacaoUnitaria,
        BigDecimal variacaoPercentual) {
}
