package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.TemaResponse;
import br.com.cactusdigital.erp.loja.entity.TipoMarca;
import br.com.cactusdigital.erp.loja.service.MarcaLojaService;
import br.com.cactusdigital.erp.loja.service.TemaLojaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** White label público (sem token, só GET): tema único, imagens de marca e resolução por domínio. */
@Tag(name = "White label (público)")
@RestController
@RequestMapping("/api/v1/vitrine")
@RequiredArgsConstructor
public class WhiteLabelVitrineController {

    private final TemaLojaService tema;
    private final MarcaLojaService marca;

    @Operation(summary = "Tudo para vestir a loja: marca, cores, estilo, home, SEO, textos, menus, blocos e páginas")
    @GetMapping("/{subdominio}/tema")
    public ResponseEntity<TemaResponse> tema(@PathVariable String subdominio) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(tema.daVitrine(subdominio));
    }

    @Operation(summary = "Imagem de marca", description = "tipo = logo-escuro | favicon | imagem-social (logo claro: /logo)")
    @GetMapping("/{subdominio}/marca/{tipo}")
    public ResponseEntity<Resource> marca(@PathVariable String subdominio, @PathVariable String tipo) {
        var c = marca.daVitrine(subdominio, TipoMarca.doSlug(tipo));
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic())
                .contentType(MediaType.parseMediaType(c.contentType())).body(c.arquivo());
    }

    @Operation(summary = "Loja de um domínio próprio", description = "Devolve o subdomínio para o storefront resolver o tenant pelo host")
    @GetMapping("/dominio/{host}")
    public Map<String, String> dominio(@PathVariable String host) {
        return Map.of("subdominio", tema.subdominioDoDominio(host));
    }
}
