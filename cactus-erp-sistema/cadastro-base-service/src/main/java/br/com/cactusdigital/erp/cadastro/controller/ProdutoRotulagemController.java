package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.dto.ProdutoRotulagemDTO;
import br.com.cactusdigital.erp.cadastro.service.ProdutoRotulagemService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Rotulagem", description = "Alergênicos e informação nutricional do produto")
@RestController
@RequestMapping("/api/v1/produtos/{produtoId}/rotulagem")
@RequiredArgsConstructor
public class ProdutoRotulagemController {

    private final ProdutoRotulagemService service;

    /** 204 quando o produto ainda não tem rotulagem. */
    @GetMapping
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_CONSULTAR')")
    public ResponseEntity<ProdutoRotulagemDTO> buscar(@PathVariable Long produtoId) {
        return service.buscar(produtoId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_EDITAR')")
    public ProdutoRotulagemDTO salvar(@PathVariable Long produtoId, @Valid @RequestBody ProdutoRotulagemDTO request) {
        return service.salvar(produtoId, request);
    }
}
