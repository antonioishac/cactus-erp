package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Fatura e duplicatas. A soma das duplicatas deve ser igual a valorOriginal menos valorDesconto. */
public record GerarCteCobrancaRequest(
        @NotBlank @Size(max = 60) String numeroFatura,
        @NotNull @DecimalMin("0.01") @Digits(integer = 13, fraction = 2) BigDecimal valorOriginal,
        @DecimalMin("0.00") @Digits(integer = 13, fraction = 2) BigDecimal valorDesconto,
        @NotEmpty @Size(max = 120) @Valid List<Duplicata> duplicatas) {

    public record Duplicata(
            @NotBlank @Size(max = 60) String numero,
            @NotNull LocalDate dataVencimento,
            @NotNull @DecimalMin("0.01") @Digits(integer = 13, fraction = 2) BigDecimal valor) {
    }
}
