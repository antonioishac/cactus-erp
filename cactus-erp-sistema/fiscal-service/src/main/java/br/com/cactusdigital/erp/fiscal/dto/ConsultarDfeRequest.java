package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.constraints.NotNull;

public record ConsultarDfeRequest(@NotNull Long empresaId) {
}
