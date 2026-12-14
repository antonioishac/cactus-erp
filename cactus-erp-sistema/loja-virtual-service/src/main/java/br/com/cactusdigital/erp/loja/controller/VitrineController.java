package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.FacetasVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.FiltroVitrine;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.util.MultiValueMap;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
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

    @Operation(summary = "Promoções automáticas em vigor")
    @GetMapping("/promocoes")
    public List<br.com.cactusdigital.erp.loja.dto.PromocaoVitrineResponse> promocoes(@PathVariable String subdominio) {
        return service.promocoes(subdominio);
    }

    @Operation(summary = "Categorias ativas da loja")
    @GetMapping("/categorias")
    public List<CategoriaVitrineResponse> categorias(@PathVariable String subdominio) {
        return service.categorias(subdominio);
    }

    @Operation(summary = "Produtos ativos da loja", description = "Filtros opcionais: categoriaId, busca, precoMinimo, "
            + "precoMaximo, disponiveis, atributo=Nome:Valor (repetível) e ordem (NOME, MENOR_PRECO, MAIOR_PRECO). Paginado")
    @GetMapping("/produtos")
    public PageResponse<ProdutoVitrineResponse> produtos(
            @PathVariable String subdominio, @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) String busca, @RequestParam(required = false) BigDecimal precoMinimo,
            @RequestParam(required = false) BigDecimal precoMaximo, @RequestParam(defaultValue = "false") boolean disponiveis,
            @RequestParam(defaultValue = "NOME") FiltroVitrine.Ordem ordem,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> parametros, Pageable pageable) {
        FiltroVitrine filtro = new FiltroVitrine(categoriaId, busca, precoMinimo, precoMaximo, disponiveis,
                atributos(parametros.get("atributo")), ordem);
        return PageResponse.of(service.produtos(subdominio, filtro, pageable));
    }

    @Operation(summary = "Atributos e faixa de preço disponíveis para filtrar")
    @GetMapping("/facetas")
    public FacetasVitrineResponse facetas(
            @PathVariable String subdominio, @RequestParam(required = false) Long categoriaId,
            @RequestParam(required = false) String busca) {
        return service.facetas(subdominio,
                new FiltroVitrine(categoriaId, busca, null, null, false, Map.of(), FiltroVitrine.Ordem.NOME));
    }

    /** {@code Nome:Valor}; no máximo 10 atributos distintos, o resto é ignorado. */
    private static Map<String, List<String>> atributos(List<String> pares) {
        Map<String, List<String>> porNome = new LinkedHashMap<>();
        for (String par : pares == null ? List.<String>of() : pares) {
            int i = par.indexOf(':');
            if (i > 0 && i < par.length() - 1 && (porNome.size() < 10 || porNome.containsKey(par.substring(0, i)))) {
                porNome.computeIfAbsent(par.substring(0, i), k -> new ArrayList<>()).add(par.substring(i + 1));
            }
        }
        return porNome;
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
