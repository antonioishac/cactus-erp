package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

public record TransferenciaDocumentoRequest(
        @NotNull Long depositoOrigemId,
        @NotNull Long depositoDestinoId,
        @Size(max = 250) String observacao,
        @NotEmpty @Size(max = 200) List<@NotNull @Valid Item> itens) {

    public record Item(@NotNull Long produtoId, Long loteId, @NotNull @DecimalMin(value = "0.000001") BigDecimal quantidade) {
    }
}
