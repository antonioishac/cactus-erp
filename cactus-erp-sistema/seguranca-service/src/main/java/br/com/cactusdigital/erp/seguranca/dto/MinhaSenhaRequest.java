package br.com.cactusdigital.erp.seguranca.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** O próprio usuário troca a senha: precisa provar que sabe a atual. */
public record MinhaSenhaRequest(@NotBlank @Size(max = 100) String senhaAtual,
                                @NotBlank @Size(min = 8, max = 100) String novaSenha) {
}
