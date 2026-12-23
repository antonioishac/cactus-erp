package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record ConsultarDfePorChaveRequest(
        @NotNull Long empresaId,
        @NotNull @Pattern(regexp = "\\d{44}", message = "A chave de acesso deve ter 44 dígitos") String chaveAcesso) {
}
