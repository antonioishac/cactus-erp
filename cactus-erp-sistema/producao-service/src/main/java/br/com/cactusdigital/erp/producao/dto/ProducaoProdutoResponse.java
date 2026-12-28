package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;

/**
 * Apontamentos concluídos do período somados por produto. {@code comparado}: custo real só das ordens com previsão,
 * para o desvio não misturar as sem previsão. Custos vêm nulos sem CUSTO_CONSULTAR.
 */
public record ProducaoProdutoResponse(Long produtoId, BigDecimal boa, BigDecimal refugo, BigDecimal real,
        BigDecimal previsto, BigDecimal comparado) {
}
