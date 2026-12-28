package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/** Sobra de outra filial que cobre (no todo ou em parte) a reposição de {@code produtoId} em {@code depositoId}. */
public record SugestaoTransferenciaResponse(
        Long produtoId, Long depositoId, Long origemEmpresaId, Long origemDepositoId, String origemDepositoNome,
        BigDecimal quantidade) {
}
