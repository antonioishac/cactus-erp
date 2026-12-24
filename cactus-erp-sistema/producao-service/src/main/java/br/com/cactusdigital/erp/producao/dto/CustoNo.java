package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Nó da árvore de custo. {@code quantidade} é o consumo bruto (já com a perda) na unidade de estoque do produto;
 * com {@code completo=false} os valores são parciais.
 */
public record CustoNo(Long produtoId, String codigoInterno, String nome, String unidade, BigDecimal quantidade,
        BigDecimal perdaPercentual, BigDecimal custoUnitario, BigDecimal custoTotal, OrigemCusto origem, boolean completo,
        Long fichaId, List<CustoNo> componentes) {
}
