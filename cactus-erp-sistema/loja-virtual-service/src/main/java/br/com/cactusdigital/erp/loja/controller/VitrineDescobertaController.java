package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.CotacaoFreteVitrineRequest;
import br.com.cactusdigital.erp.loja.dto.CotacaoFreteVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ProdutoVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.SugestoesBuscaResponse;
import br.com.cactusdigital.erp.loja.service.VitrineDescobertaService;
import br.com.cactusdigital.erp.loja.service.VitrineFreteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** API pública da vitrine: autocomplete, relacionados, mais vendidos e cotação de frete sem carrinho. */
@Tag(name = "Vitrine v2 (público)")
@RestController
@RequestMapping("/api/v1/vitrine/{subdominio}")
@RequiredArgsConstructor
public class VitrineDescobertaController {

    private final VitrineDescobertaService descoberta;
    private final VitrineFreteService frete;

    @Operation(summary = "Autocomplete da busca", description = "Produtos (até 6), categorias (até 4) e marcas (até 4) que contêm o "
            + "termo, sem diferenciar acento/maiúscula. Menos de 2 caracteres devolve listas vazias")
    @GetMapping("/busca/sugestoes")
    public SugestoesBuscaResponse sugestoes(@PathVariable String subdominio, @RequestParam(name = "q", defaultValue = "") String q) {
        return descoberta.sugerir(subdominio, q);
    }

    @Operation(summary = "Mais vendidos da loja ou de uma categoria (com subcategorias)")
    @GetMapping("/produtos/mais-vendidos")
    public List<ProdutoVitrineResponse> maisVendidos(@PathVariable String subdominio,
            @RequestParam(required = false) Long categoriaId, @RequestParam(defaultValue = "8") int limite) {
        return descoberta.maisVendidos(subdominio, categoriaId, limite);
    }

    @Operation(summary = "Produtos relacionados", description = "Mesma categoria por mais vendidos; completa com a mesma marca")
    @GetMapping("/produtos/{produtoId}/relacionados")
    public List<ProdutoVitrineResponse> relacionados(@PathVariable String subdominio, @PathVariable Long produtoId,
            @RequestParam(defaultValue = "8") int limite) {
        return descoberta.relacionados(subdominio, produtoId, limite);
    }

    @Operation(summary = "Quem comprou também comprou", description = "Produtos dos mesmos pedidos; sem histórico, devolve os relacionados")
    @GetMapping("/produtos/{produtoId}/quem-comprou-tambem")
    public List<ProdutoVitrineResponse> quemComprouTambem(@PathVariable String subdominio, @PathVariable Long produtoId,
            @RequestParam(defaultValue = "8") int limite) {
        return descoberta.quemComprouTambem(subdominio, produtoId, limite);
    }

    @Operation(summary = "Leve também (carrinho)", description = "A partir das variantes do carrinho: comprados juntos, completando "
            + "com os mais vendidos; só disponíveis e fora do carrinho")
    @GetMapping("/leve-tambem")
    public List<ProdutoVitrineResponse> levaTambem(@PathVariable String subdominio,
            @RequestParam List<Long> varianteIds, @RequestParam(defaultValue = "4") int limite) {
        return descoberta.levaTambem(subdominio, varianteIds, limite);
    }

    @Operation(summary = "Simular frete por CEP e itens", description = "Retirada na loja + Econômico/Padrão/Expresso do provedor, com "
            + "prazo e valor; aplica o frete grátis da loja e informa quanto falta para atingi-lo. O valor do pedido é sempre recalculado no checkout")
    @PostMapping("/frete/cotacao")
    public CotacaoFreteVitrineResponse cotarFrete(@PathVariable String subdominio, @Valid @RequestBody CotacaoFreteVitrineRequest request) {
        return frete.cotar(subdominio, request);
    }
}
