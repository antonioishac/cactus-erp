package br.com.cactusdigital.erp.cadastro.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Foto por URL: a do upload ({@code POST /api/v1/produtos/imagens/upload}) ou uma já hospedada em outro lugar. */
public record ProdutoImagemDTO(
        @NotBlank @Size(max = 500) String url,
        @Size(max = 64) String hashArquivo,
        boolean principal,
        Integer ordem,
        Situacao situacao) {
}
