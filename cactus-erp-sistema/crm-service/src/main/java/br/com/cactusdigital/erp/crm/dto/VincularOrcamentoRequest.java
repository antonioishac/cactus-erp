package br.com.cactusdigital.erp.crm.dto;

import jakarta.validation.constraints.NotNull;

public record VincularOrcamentoRequest(@NotNull Long orcamentoId) {
}
