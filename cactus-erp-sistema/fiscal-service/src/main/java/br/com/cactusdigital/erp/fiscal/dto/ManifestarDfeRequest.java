package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** {@code justificativa} só é exigida (15 a 255 caracteres) em {@code NAO_REALIZADA}; nos demais tipos é ignorada. */
public record ManifestarDfeRequest(
        @NotNull TipoManifestacao tipo,
        @Size(max = 255) String justificativa) {
}
