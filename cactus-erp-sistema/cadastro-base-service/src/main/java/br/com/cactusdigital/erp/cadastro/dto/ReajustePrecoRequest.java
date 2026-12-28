package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Reajuste percentual do preço de venda dos produtos ativos que batem com o filtro.
 * {@code centavos} (opcional) sobe o preço até o próximo valor com esse final (ex.: 90 → 12,90).
 * {@code simular} só devolve a prévia.
 */
public record ReajustePrecoRequest(
        String nome,
        Long produtoSubgrupoId,
        Long produtoMarcaId,
        boolean todosOsProdutos,
        @NotNull @DecimalMin("-90") @DecimalMax("500") BigDecimal percentual,
        @Min(0) @Max(99) Integer centavos,
        boolean simular) {
}
