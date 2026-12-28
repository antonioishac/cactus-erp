package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** {@code percentualCusto}: em todos os itens (somando 100) ou em nenhum (rateio pela quantidade). */
public record TransformacaoRequest(
        @NotNull Long depositoId,
        @NotNull Long produtoId,
        @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
        @NotEmpty @Size(max = 50) List<@Valid @NotNull Item> itens,
        @Size(max = 200) String observacao) {

    public record Item(@NotNull Long produtoId, @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
            @DecimalMin("0") BigDecimal percentualCusto) {
    }
}
