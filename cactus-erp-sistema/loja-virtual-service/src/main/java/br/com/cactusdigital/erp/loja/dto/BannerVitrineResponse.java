package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.PosicaoBanner;

/** Banner vigente para a home. A imagem sai em {@code /api/v1/vitrine/{subdominio}/banners/{id}/imagem}. */
public record BannerVitrineResponse(
        Long id,
        String titulo,
        String subtitulo,
        String textoBotao,
        String link,
        PosicaoBanner posicao,
        boolean temImagem,
        /** Muda a cada troca de imagem; serve para furar cache. */
        String versaoImagem) {
}
