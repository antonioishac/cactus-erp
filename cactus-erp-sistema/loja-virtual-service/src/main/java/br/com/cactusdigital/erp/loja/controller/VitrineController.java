package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.loja.dto.CategoriaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.LojaVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ProdutoVitrineResponse;
import br.com.cactusdigital.erp.loja.service.VitrineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API pública (sem token) de leitura do catálogo, consumida pelo storefront. Só GET. */
@Tag(name = "Vitrine (público)")
@RestController
@RequestMapping("/api/v1/vitrine/{subdominio}")
@RequiredArgsConstructor
public class VitrineController {

    private final VitrineService service;

    @Operation(summary = "Dados públicos da loja pelo subdomínio")
    @GetMapping
    public LojaVitrineResponse loja(@PathVariable String subdominio) {
        return service.loja(subdominio);
    }

    @Operation(summary = "Categorias ativas da loja")
    @GetMapping("/categorias")
    public List<CategoriaVitrineResponse> categorias(@PathVariable String subdominio) {
        return service.categorias(subdominio);
    }

    @Operation(summary = "Produtos ativos da loja", description = "Filtros opcionais: categoriaId e busca (parte do nome). Paginado")
    @GetMapping("/produtos")
    public PageResponse<ProdutoVitrineResponse> produtos(
            @PathVariable String subdominio, @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) String busca, Pageable pageable) {
        return PageResponse.of(service.produtos(subdominio, categoriaId, busca, pageable));
    }

    @Operation(summary = "Arquivo de uma imagem de produto ativo")
    @GetMapping("/imagens/{imagemId}")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> imagem(
            @PathVariable String subdominio, @PathVariable Long imagemId) {
        var c = service.imagem(subdominio, imagemId);
        // Uma imagem nunca muda de conteúdo (trocar = novo id), então pode ficar em cache.
        return org.springframework.http.ResponseEntity.ok()
                .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofDays(1)).cachePublic())
                .contentType(org.springframework.http.MediaType.parseMediaType(c.contentType()))
                .body(c.arquivo());
    }

    @Operation(summary = "Logo da loja")
    @GetMapping("/logo")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> logo(@PathVariable String subdominio) {
        var c = service.logo(subdominio);
        return org.springframework.http.ResponseEntity.ok()
                .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofDays(1)).cachePublic())
                .contentType(org.springframework.http.MediaType.parseMediaType(c.contentType()))
                .body(c.arquivo());
    }

    @Operation(summary = "Detalhe de um produto ativo da loja")
    @GetMapping("/produtos/{produtoId}")
    public ProdutoVitrineResponse produto(@PathVariable String subdominio, @PathVariable Long produtoId) {
        return service.produto(subdominio, produtoId);
    }
}
