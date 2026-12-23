package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.ProvedorIa;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Cadastro/troca da chave própria de IA. {@code chave} é obrigatória ao criar e opcional ao alterar (vazia = mantém a
 * atual). {@code urlBase} só vale para OPENAI_COMPATIVEL. O {@code toString} nunca mostra a chave.
 */
public record CredencialRequest(
        @NotNull ProvedorIa provedor,
        @Size(max = 300) String urlBase,
        @NotBlank @Size(max = 100) String modelo,
        @Size(min = 8, max = 512) @Pattern(regexp = "^[\\x21-\\x7E]*$", message = "A chave não pode ter espaços nem caracteres especiais") String chave,
        Boolean ativa) {

    @Override
    public String toString() {
        return "CredencialRequest[provedor=" + provedor + ", modelo=" + modelo + ", chave=<oculta>]";
    }
}
