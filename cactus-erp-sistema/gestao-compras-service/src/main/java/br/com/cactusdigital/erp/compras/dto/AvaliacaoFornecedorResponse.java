package br.com.cactusdigital.erp.compras.dto;

import java.math.BigDecimal;

/**
 * Entregas do fornecedor no período. Entram só os pedidos já recebidos por inteiro ou com a entrega prevista vencida;
 * {@code pedidosComPrazo} é a base de pontualidade (os que têm data prevista).
 */
public record AvaliacaoFornecedorResponse(Long fornecedorId, int pedidos, int pedidosComPrazo, int pedidosAtrasados,
        BigDecimal atrasoMedioDias, BigDecimal percentualAtendido) {
}
