package br.com.cactusdigital.erp.producao.client;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface CustoEstoque {

    /** Custo médio por produto na empresa; produto sem custo não aparece no mapa. */
    Map<Long, BigDecimal> custosMedios(Long empresaId, List<Long> produtoIds);
}
