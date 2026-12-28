package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/** Cotação de frete sem carrinho: CEP + itens (variante e quantidade). */
public record CotacaoFreteVitrineRequest(
        String cep,
        @NotEmpty @Size(max = 50) List<@Valid Item> itens,
        /** Opcional: código de cupom FRETE_GRATIS a simular (nenhum uso é consumido). */
        @Size(max = 30) String cupom,
        /** Opcional: bairro, para a taxa de entrega por bairro. */
        @Size(max = 80) String bairro) {

    public record Item(@NotNull Long varianteId, @NotNull @DecimalMin("0.001") BigDecimal quantidade) {
    }
}
