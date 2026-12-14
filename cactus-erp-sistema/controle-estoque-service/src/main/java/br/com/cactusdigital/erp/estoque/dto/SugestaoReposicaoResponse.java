package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;

/**
 * Produto cujo estoque disponível acaba antes do prazo de reposição (mais uma folga de 7 dias).
 * {@code urgencia}: {@code REPOR_AGORA} (não cobre o prazo) ou {@code ATENCAO}.
 */
public record SugestaoReposicaoResponse(
        Long produtoId,
        String produtoNome,
        BigDecimal quantidadeDisponivel,
        BigDecimal consumoDiario,
        BigDecimal diasCobertura,
        BigDecimal quantidadeSugerida,
        String urgencia) {
}
