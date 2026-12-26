package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.estoque.dto.ComposicaoVendaRequest;
import br.com.cactusdigital.erp.estoque.service.MontagemVendaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Composição de venda", description = "Insumos baixados na venda, publicados pelas fichas do producao-service")
@RestController
@RequestMapping("/api/v1/composicoes-venda")
@RequiredArgsConstructor
public class ComposicaoVendaController {

    private final MontagemVendaService service;

    @Operation(summary = "Substituir a composição de venda de um produto na empresa")
    @PutMapping
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public ResponseEntity<Void> substituir(@Valid @RequestBody ComposicaoVendaRequest request) {
        service.substituir(request);
        return ResponseEntity.noContent().build();
    }
}
