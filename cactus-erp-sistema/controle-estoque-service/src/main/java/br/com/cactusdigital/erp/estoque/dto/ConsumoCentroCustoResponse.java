package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

public record ConsumoCentroCustoResponse(Long centroCustoId, String centroCustoNome, Long requisicoes, BigDecimal custoTotal) {
}
