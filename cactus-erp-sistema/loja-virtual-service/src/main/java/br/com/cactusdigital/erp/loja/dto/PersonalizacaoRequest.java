package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Campo nulo ou vazio limpa o valor. Cores no formato #rrggbb. */
public record PersonalizacaoRequest(
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corPrimaria,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corSecundaria,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corDestaque,
        @Size(max = 120) String slogan,
        @Size(max = 160) String textoAnuncio,
        @Size(max = 1000) String sobre,
        @Size(max = 20) String whatsapp,
        @Size(max = 100) String instagram,
        @Size(max = 100) String facebook,
        @Size(max = 300) String textoRodape) {
}
