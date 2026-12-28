package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.FacetasVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.FiltroVitrine;
import io.swagger.v3.oas.annotations.Parameter;
import org.springframework.util.MultiValueMap;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.web.PageableDefault;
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
@org.springframework.validation.annotation.Validated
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

    @Operation(summary = "Complementos do produto (só opções ativas)")
    @GetMapping("/produtos/{id}/opcoes")
    public List<br.com.cactusdigital.erp.loja.dto.GrupoOpcaoDto> opcoes(@PathVariable String subdominio, @PathVariable Long id) {
        return service.opcoes(subdominio, id);
    }

    @Operation(summary = "Promoções automáticas em vigor")
    @GetMapping("/promocoes")
    public List<br.com.cactusdigital.erp.loja.dto.PromocaoVitrineResponse> promocoes(@PathVariable String subdominio) {
        return service.promocoes(subdominio);
    }

    @Operation(summary = "Preço por horário e combos")
    @GetMapping("/ofertas")
    public List<br.com.cactusdigital.erp.loja.dto.OfertaDtos.Vitrine> ofertas(@PathVariable String subdominio) {
        return service.ofertas(subdominio);
    }

    @Operation(summary = "Categorias ativas da loja")
    @GetMapping("/categorias")
    public List<CategoriaVitrineResponse> categorias(@PathVariable String subdominio) {
        return service.categorias(subdominio);
    }

    @Operation(summary = "Produtos ativos da loja", description = "Filtros opcionais: categoriaId (repetível; inclui subcategorias), "
            + "busca (termos em nome/marca/categoria, sem acento/maiúscula), marca (repetível), precoMinimo, precoMaximo, notaMinima (1-5), "
            + "promocao (ou emPromocao), freteGratis, disponiveis, atributo=Nome:Valor (repetível; ex.: atributo=Cor:Azul). Ordem: RELEVANCIA (padrão), "
            + "NOME, MENOR_PRECO, MAIOR_PRECO, MAIS_VENDIDOS, MELHOR_AVALIADOS, LANCAMENTOS, MAIOR_DESCONTO. Paginado (page, size ≤ 100); "
            + "totalRegistros traz o total para 'Mostrando N produtos'")
    @GetMapping("/produtos")
    public PageResponse<ProdutoVitrineResponse> produtos(
            @PathVariable String subdominio, @RequestParam(name = "categoriaId", required = false) List<Long> categorias,
            @RequestParam(required = false) String busca, @RequestParam(name = "marca", required = false) List<String> marcas,
            @RequestParam(required = false) BigDecimal precoMinimo, @RequestParam(required = false) BigDecimal precoMaximo,
            @RequestParam(required = false) @Min(1) @Max(5) Integer notaMinima,
            @RequestParam(name = "promocao", defaultValue = "false") boolean promocao,
            @RequestParam(name = "emPromocao", defaultValue = "false") boolean emPromocao,
            @RequestParam(name = "freteGratis", defaultValue = "false") boolean freteGratis,
            @RequestParam(defaultValue = "false") boolean disponiveis,
            @RequestParam(defaultValue = "RELEVANCIA") FiltroVitrine.Ordem ordem,
            @Parameter(hidden = true) @RequestParam MultiValueMap<String, String> parametros,
            @PageableDefault(size = 24) Pageable pageable) {
        FiltroVitrine filtro = new FiltroVitrine(categorias, busca, precoMinimo, precoMaximo, disponiveis,
                atributos(parametros.get("atributo")), ordem, marcas == null ? List.of() : marcas, notaMinima, promocao || emPromocao, freteGratis);
        return PageResponse.of(service.produtos(subdominio, filtro,
                org.springframework.data.domain.PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), 100))));
    }

    @Operation(summary = "Facetas para os filtros", description = "Faixa de preço, contagens por categoria (com subcategorias somadas), "
            + "marca, atributo (ex.: Cor), nota mínima (4/3/2/1 estrelas ou mais), promoção, frete grátis e disponíveis. Calculadas sobre "
            + "categoriaId e busca; os demais filtros não escondem opções")
    @GetMapping("/facetas")
    public FacetasVitrineResponse facetas(
            @PathVariable String subdominio, @RequestParam(name = "categoriaId", required = false) List<Long> categorias,
            @RequestParam(required = false) String busca) {
        return service.facetas(subdominio, FiltroVitrine.universo(categorias, busca));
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
