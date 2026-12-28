package br.com.cactusdigital.erp.estoque.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Base agregada da empresa para os indicadores de estoque do business-intelligence-service: depósitos ativos,
 * inventários finalizados e movimentos de perda desde a data informada, numa única chamada.
 * {@code truncado} indica que algum limite de linhas foi atingido (o consumidor deve avisar).
 */
public record IndicadoresEstoqueBaseResponse(
        List<Long> depositos,
        List<InventarioBase> inventarios,
        List<PerdaBase> perdas,
        boolean truncado) {

    public record InventarioBase(String situacao, Instant dataFechamento, List<ItemBase> itens) {
    }

    public record ItemBase(BigDecimal quantidadeContada, BigDecimal quantidadeDivergencia) {
    }

    /** Custo fica nulo quando o usuário não tem CUSTO_CONSULTAR (ver OcultacaoCustoAdvice). */
    public record PerdaBase(BigDecimal quantidade, BigDecimal custoUnitario, Instant dataMovimento) {
    }

    public IndicadoresEstoqueBaseResponse semCustos() {
        return new IndicadoresEstoqueBaseResponse(depositos, inventarios,
                perdas.stream().map(p -> new PerdaBase(p.quantidade(), null, p.dataMovimento())).toList(), truncado);
    }
}
