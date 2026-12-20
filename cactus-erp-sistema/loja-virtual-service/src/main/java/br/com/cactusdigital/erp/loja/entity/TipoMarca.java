package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.exception.NotFoundException;

/** Imagens de marca além do logo claro (que fica em {@code Loja.logoChave}). {@code slug} é o segmento da URL. */
public enum TipoMarca {
    LOGO_ESCURO("logo-escuro", 1024L * 1024),
    FAVICON("favicon", 256L * 1024),
    IMAGEM_SOCIAL("imagem-social", 2L * 1024 * 1024);

    private final String slug;
    private final long tamanhoMaximo;

    TipoMarca(String slug, long tamanhoMaximo) {
        this.slug = slug;
        this.tamanhoMaximo = tamanhoMaximo;
    }

    public String slug() {
        return slug;
    }

    public long tamanhoMaximo() {
        return tamanhoMaximo;
    }

    public static TipoMarca doSlug(String slug) {
        for (TipoMarca t : values()) {
            if (t.slug.equalsIgnoreCase(slug)) {
                return t;
            }
        }
        throw NotFoundException.of("Imagem de marca", slug);
    }
}
