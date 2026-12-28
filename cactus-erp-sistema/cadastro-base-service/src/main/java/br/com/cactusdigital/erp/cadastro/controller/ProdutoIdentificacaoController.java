package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.dto.ProdutoIdentificacao;
import br.com.cactusdigital.erp.cadastro.service.ProdutoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Produto - identificação", description = "Leitura mínima para quem só conta inventário")
@RestController
@RequestMapping("/api/v1/produtos/identificacao")
@PreAuthorize("hasAnyAuthority('CADASTRO_PRODUTO_CONSULTAR', 'ESTOQUE_INVENTARIO_CONTAR')")
@RequiredArgsConstructor
public class ProdutoIdentificacaoController {

    private final ProdutoService produtoService;

    @Operation(summary = "Identificar produto por id")
    @GetMapping("/{id}")
    public ProdutoIdentificacao buscarPorId(@PathVariable Long id) {
        return ProdutoIdentificacao.de(produtoService.buscarPorId(id));
    }

    @Operation(summary = "Identificar pelo código lido", description = "Código exato: barras (unidade ou embalagem) e, se não achar, código interno. No máximo um produto.")
    @GetMapping
    public List<ProdutoIdentificacao> buscarPorCodigo(@RequestParam String codigo) {
        String lido = codigo.trim();
        if (lido.isEmpty()) {
            return List.of();
        }
        var um = PageRequest.of(0, 1);
        var achados = produtoService.listar(null, null, lido, null, null, null, um);
        if (achados.isEmpty()) {
            achados = produtoService.listar(null, lido, null, null, null, null, um);
        }
        return achados.stream().map(ProdutoIdentificacao::de).toList();
    }
}
