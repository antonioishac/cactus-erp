package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConfirmarAcessoRequest(@NotBlank @Size(max = 100) String token) {
}
