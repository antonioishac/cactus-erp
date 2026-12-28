package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Token que vai nos links do e-mail de carrinho abandonado. */
public record LembreteTokenRequest(@NotBlank @Size(max = 36) String token) {
}
