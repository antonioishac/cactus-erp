package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.loja.dto.AvaliacaoResponse;
import br.com.cactusdigital.erp.loja.dto.AvaliacaoVitrineResponse;
import br.com.cactusdigital.erp.loja.dto.ModerarAvaliacaoRequest;
import br.com.cactusdigital.erp.loja.service.AvaliacaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Avaliações")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class AvaliacaoController {

    private final AvaliacaoService service;

    @Operation(summary = "Avaliações publicadas de um produto (público)")
    @GetMapping("/vitrine/{subdominio}/produtos/{produtoId}/avaliacoes")
    public PageResponse<AvaliacaoVitrineResponse> daVitrine(
            @PathVariable String subdominio, @PathVariable Long produtoId, Pageable pageable) {
        return PageResponse.of(service.daVitrine(subdominio, produtoId, pageable));
    }

    @Operation(summary = "Avaliações recebidas pela loja")
    @GetMapping("/avaliacoes")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PageResponse<AvaliacaoResponse> listar(
            @RequestParam(required = false) Long lojaId,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(service.listar(lojaId, pageable));
    }

    @Operation(summary = "Ocultar/publicar e responder")
    @PutMapping("/avaliacoes/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public AvaliacaoResponse moderar(@PathVariable Long id, @Valid @RequestBody ModerarAvaliacaoRequest request) {
        return service.moderar(id, request.oculta(), request.resposta());
    }
}
