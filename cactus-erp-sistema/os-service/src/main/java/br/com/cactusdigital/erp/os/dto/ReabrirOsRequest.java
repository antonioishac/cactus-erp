package br.com.cactusdigital.erp.os.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReabrirOsRequest(@NotBlank @Size(max = 450) String motivo) {
}
