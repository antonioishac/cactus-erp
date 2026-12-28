package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.NotNull;

public record DisponibilidadeFilialDTO(@NotNull Long empresaId, boolean disponivel) {
}
