package br.com.cactusdigital.erp.vendas.client;

import java.math.BigDecimal;

public record AjustarEventoClientRequest(Long empresaId, String evento, Long origemId, BigDecimal valorFinal, String motivo) {
}
