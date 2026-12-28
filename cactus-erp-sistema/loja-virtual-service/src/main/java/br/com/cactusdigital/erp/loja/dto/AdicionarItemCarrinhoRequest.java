package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record AdicionarItemCarrinhoRequest(
        @NotNull Long varianteProdutoLojaId,
        @NotNull @DecimalMin(value = "0.000001") BigDecimal quantidade,
        /** ids das opções escolhidas (complementos) */
        @jakarta.validation.constraints.Size(max = 60) java.util.List<@NotNull Long> opcoes,
        @jakarta.validation.constraints.Size(max = 200) String observacao) {
}
