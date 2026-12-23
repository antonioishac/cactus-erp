package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ConsultarDfePorNsuRequest(
        @NotNull Long empresaId,
        @NotNull @Pattern(regexp = "\\d{1,15}", message = "NSU deve ter de 1 a 15 dígitos") String nsu) {
}
