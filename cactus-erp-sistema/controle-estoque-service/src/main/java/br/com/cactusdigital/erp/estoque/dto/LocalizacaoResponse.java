package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

public record LocalizacaoResponse(Long produtoId, String depositoNome, String codigo, BigDecimal quantidade) {
}
