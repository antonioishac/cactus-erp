package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BlocoConfiancaRequest(
        @Pattern(regexp = "^[a-z0-9-]{1,30}$", message = "nome de ícone inválido") String icone,
        @NotBlank @Size(max = 60) String titulo,
        @Size(max = 160) String descricao) {
}
