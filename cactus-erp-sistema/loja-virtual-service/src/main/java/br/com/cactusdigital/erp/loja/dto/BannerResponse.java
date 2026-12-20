package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.PosicaoBanner;
import java.time.LocalDate;

public record BannerResponse(
        Long id,
        Long lojaId,
        String titulo,
        String subtitulo,
        String textoBotao,
        String link,
        PosicaoBanner posicao,
        boolean temImagem,
        int ordem,
        LocalDate inicioEm,
        LocalDate fimEm,
        Situacao situacao,
        /** Ativo e dentro do agendamento hoje. */
        boolean vigente) {
}
