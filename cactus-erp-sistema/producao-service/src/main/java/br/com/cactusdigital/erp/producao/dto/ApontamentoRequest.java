package br.com.cactusdigital.erp.producao.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * {@code chave} identifica o apontamento: reenviar a mesma não baixa o estoque de novo. Sem {@code consumos}, o consumo é
 * proporcional ao previsto para (boa + refugo).
 */
public record ApontamentoRequest(@NotBlank @Size(max = 64) String chave,
        @NotNull @DecimalMin("0") BigDecimal quantidadeBoa, @DecimalMin("0") BigDecimal quantidadeRefugo,
        @Size(max = 250) String motivoRefugo, List<@Valid Consumo> consumos) {

    public record Consumo(@NotNull Long produtoId, @NotNull @DecimalMin("0") BigDecimal quantidade) {
    }
}
