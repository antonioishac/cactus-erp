package br.com.cactusdigital.erp.compras.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** {@code chave} identifica a tentativa: repetir o envio devolve a mesma devolução. */
public record DevolucaoCompraRequest(
        @NotBlank @Size(max = 64) String chave,
        @NotBlank @Size(max = 250) String motivo,
        @NotEmpty @Valid List<Item> itens) {

    public record Item(
            @NotNull Long pedidoCompraItemId,
            @NotNull @Positive BigDecimal quantidade,
            @NotNull Long depositoId,
            Long loteId) {
    }
}
