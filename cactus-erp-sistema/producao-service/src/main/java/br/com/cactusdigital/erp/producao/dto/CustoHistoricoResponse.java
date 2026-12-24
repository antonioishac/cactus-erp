package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record CustoHistoricoResponse(Long id, Instant data, BigDecimal quantidade, BigDecimal custoTotal,
        BigDecimal custoUnitario, boolean completo, String registradoPor) {
}
