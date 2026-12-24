package br.com.cactusdigital.erp.producao.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Preço sugerido x atual. Com o custo incompleto não há sugestão nem margem (sairiam subestimadas).
 * {@code margemAtualPercentual} é o lucro que sobra no preço atual depois de custo e deduções.
 */
public record PrecoResponse(Long fichaId, Long produtoId, Long perfilId, BigDecimal custoUnitario, boolean completo,
        List<String> semCusto, BigDecimal precoSugerido, BigDecimal precoAtual, BigDecimal diferenca,
        BigDecimal margemAtualPercentual, BigDecimal lucroAlvoPercentual) {
}
