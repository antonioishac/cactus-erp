package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ContatoCarrinhoRequest(@NotBlank @Email @Size(max = 120) String email) {
}
