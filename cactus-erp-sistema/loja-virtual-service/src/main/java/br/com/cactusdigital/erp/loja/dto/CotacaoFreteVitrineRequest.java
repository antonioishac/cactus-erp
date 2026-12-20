package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** Cotação de frete sem carrinho: CEP + itens (variante e quantidade). */
public record CotacaoFreteVitrineRequest(
        @NotBlank String cep,
        @NotEmpty @Size(max = 50) List<@Valid Item> itens) {

    public record Item(@NotNull Long varianteId, @NotNull @DecimalMin("0.001") BigDecimal quantidade) {
    }
}
