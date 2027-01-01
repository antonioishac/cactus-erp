package br.com.cactusdigital.erp.compras.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EstornarDevolucaoRequest(@NotBlank @Size(max = 250) String motivo) {
}
