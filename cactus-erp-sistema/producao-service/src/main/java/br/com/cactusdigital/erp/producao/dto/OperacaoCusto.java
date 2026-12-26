package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;

public record OperacaoCusto(String descricao, String centro, BigDecimal minutos, BigDecimal custoHora, BigDecimal custoTotal) {
}
