package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ConfirmarCodigoRequest(@NotBlank @Email @Size(max = 120) String email, @NotBlank @Pattern(regexp = "\\d{6}") String codigo) {
}
