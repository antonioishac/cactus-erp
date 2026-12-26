package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;
import java.util.List;

/** Custo previsto da ficha. Com {@code completo=false}, os totais não incluem os produtos de {@code semCusto}. */
public record CustoResponse(Long fichaId, Long produtoId, String codigoInterno, String nome, String unidade,
        BigDecimal quantidade, BigDecimal custoTotal, BigDecimal custoUnitario, boolean completo, List<String> semCusto,
        List<CustoNo> componentes,
        BigDecimal custoOperacoes, List<OperacaoCusto> operacoes) {
}
