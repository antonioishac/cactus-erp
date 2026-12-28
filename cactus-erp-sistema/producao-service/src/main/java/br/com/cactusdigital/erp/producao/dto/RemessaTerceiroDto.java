package br.com.cactusdigital.erp.producao.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Na criação, nome, unidade, saldo e retornos são ignorados. */
public record RemessaTerceiroDto(Long id, @NotNull Long empresaId, @NotBlank @Size(max = 150) String terceiro,
        @NotNull Long produtoId, String produtoNome, String unidade,
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6) BigDecimal quantidade,
        BigDecimal saldo, @NotNull @PastOrPresent LocalDate dataRemessa, LocalDate prazoRetorno,
        @Size(max = 60) String documento, List<Retorno> retornos) {

    public record Retorno(@NotNull @PastOrPresent LocalDate data,
            @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 12, fraction = 6) BigDecimal quantidade,
            @Size(max = 60) String documento) {
    }
}
