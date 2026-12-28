package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import java.math.BigDecimal;

/**
 * {@code consumoPorUnidade}: quanto do insumo (na unidade de estoque dele) vai em 1 unidade do produto, com perdas e
 * somando todos os caminhos. {@code direto}: o insumo está na própria ficha, e não só em uma subficha.
 */
public record OndeUsadoResponse(Long fichaId, Long produtoId, String descricao, int versao, TipoFicha tipo,
        boolean direto, BigDecimal consumoPorUnidade) {
}
