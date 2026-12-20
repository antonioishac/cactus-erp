package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.BannerVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.PersonalizacaoResponse;
import br.com.cactusdigital.erp.loja.service.BannerService;
import br.com.cactusdigital.erp.loja.service.ImagemProdutoService;
import br.com.cactusdigital.erp.loja.service.PersonalizacaoLojaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Leitura pública (sem login) de banners vigentes e da personalização de marca da loja. */
@Tag(name = "Vitrine — banners e marca")
@RestController
@RequestMapping("/api/v1/vitrine/{subdominio}")
@RequiredArgsConstructor
public class BannerVitrineController {

    private final BannerService banners;
    private final PersonalizacaoLojaService personalizacao;

    @Operation(summary = "Banners vigentes da home", description = "Só ativos e dentro do agendamento, em ordem (HERO antes de FAIXA)")
    @GetMapping("/banners")
    public List<BannerVitrineResponse> listar(@PathVariable String subdominio) {
        return banners.vigentes(subdominio);
    }

    @Operation(summary = "Imagem de um banner vigente")
    @GetMapping("/banners/{id}/imagem")
    public ResponseEntity<Resource> imagem(@PathVariable String subdominio, @PathVariable Long id) {
        ImagemProdutoService.Conteudo c = banners.imagemVigente(subdominio, id);
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .contentType(MediaType.parseMediaType(c.contentType())).body(c.arquivo());
    }

    @Operation(summary = "Marca da loja", description = "Cores, slogan, aviso do topo, redes sociais e rodapé")
    @GetMapping("/personalizacao")
    public PersonalizacaoResponse marca(@PathVariable String subdominio) {
        return personalizacao.daVitrine(subdominio);
    }
}
