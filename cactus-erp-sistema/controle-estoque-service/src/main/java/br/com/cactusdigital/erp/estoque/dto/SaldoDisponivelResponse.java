package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

public record SaldoDisponivelResponse(Long produtoId, Long depositoId, BigDecimal disponivel) {
}
