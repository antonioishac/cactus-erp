package br.com.cactusdigital.erp.sincronizacao.dto;

import java.math.BigDecimal;

public record LocalizacaoSincronizacaoResponse(String depositoNome, String codigo, BigDecimal quantidade) {
}
