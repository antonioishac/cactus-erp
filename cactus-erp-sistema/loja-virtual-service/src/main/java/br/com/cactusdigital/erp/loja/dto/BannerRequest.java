package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.PosicaoBanner;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record BannerRequest(
        @NotNull Long lojaId,
        @NotBlank @Size(max = 120) String titulo,
        @Size(max = 200) String subtitulo,
        @Size(max = 40) String textoBotao,
        @Size(max = 300) String link,
        PosicaoBanner posicao,
        LocalDate inicioEm,
        LocalDate fimEm) {
}
