package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Dados do cartão para tokenização (provedor simulado). Número e CVV são validados e descartados — nunca gravados. */
public record TokenizarCartaoRequest(
        @NotBlank @Size(min = 13, max = 23) String numero,
        @NotBlank @Size(min = 2, max = 80) String titular,
        @NotNull @Min(1) @Max(12) Integer validadeMes,
        /** 2 ou 4 dígitos (28 ou 2028). */
        @NotNull @Min(0) @Max(2100) Integer validadeAno,
        @NotBlank @Size(min = 3, max = 4) String cvv) {
}
