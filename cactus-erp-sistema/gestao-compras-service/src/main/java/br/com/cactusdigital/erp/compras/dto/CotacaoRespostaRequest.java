package br.com.cactusdigital.erp.compras.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** Item sem preço fica de fora; a quantidade é sempre a da requisição. */
public record CotacaoRespostaRequest(
        @Size(max = 50) String prazoEntrega,
        @Size(max = 50) String condicoesPagamento,
        @NotEmpty @Size(max = 500) @Valid List<Item> itens) {

    public record Item(@NotNull Long produtoId, @NotNull @Positive @Digits(integer = 9, fraction = 6) BigDecimal valorUnitario) {
    }
}
