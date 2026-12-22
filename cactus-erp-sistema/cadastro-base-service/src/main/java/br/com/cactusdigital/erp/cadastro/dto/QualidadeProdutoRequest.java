package br.com.cactusdigital.erp.cadastro.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Correção parcial de qualidade do cadastro (agente de qualidade, quando o usuário aceita a sugestão). Só os campos
 * informados mudam; os demais ficam como estão. GTIN só com dígitos (8, 12, 13 ou 14).
 */
public record QualidadeProdutoRequest(
        Long ncmId,
        @Pattern(regexp = "\\d{8}|\\d{12,14}", message = "GTIN deve ter 8, 12, 13 ou 14 dígitos") String gtin,
        @Size(min = 1, max = 150) String nome,
        Long produtoUnidadeId,
        Long produtoMarcaId,
        Long produtoSubgrupoId) {

    @JsonIgnore
    @AssertTrue(message = "Informe ao menos um campo para corrigir")
    public boolean isAlgumCampoInformado() {
        return ncmId != null || gtin != null || nome != null || produtoUnidadeId != null || produtoMarcaId != null
                || produtoSubgrupoId != null;
    }
}
