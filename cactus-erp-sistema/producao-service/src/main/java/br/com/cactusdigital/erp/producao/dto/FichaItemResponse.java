package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;

public record FichaItemResponse(Long id, Long produtoId, BigDecimal quantidade, String unidade, BigDecimal fatorConversao,
        BigDecimal perdaPercentual) {
}
