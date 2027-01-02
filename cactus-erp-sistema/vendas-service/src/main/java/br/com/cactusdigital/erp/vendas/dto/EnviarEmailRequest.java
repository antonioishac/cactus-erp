package br.com.cactusdigital.erp.vendas.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EnviarEmailRequest(@NotBlank @Email @Size(max = 150) String destinatario, @Size(max = 1000) String mensagem) {
}
