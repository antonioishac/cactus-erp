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

    @Operation(summary = "Avaliações publicadas de um produto (público)", description = "Filtros: nota (1-5) e ordem "
            + "(RECENTES, MELHORES, PIORES). Paginado, até 50 por página. Para avaliar, o comprador usa POST /vitrine/{sub}/meus-pedidos/{id}/avaliacoes")
    @GetMapping("/vitrine/{subdominio}/produtos/{produtoId}/avaliacoes")
    public PageResponse<AvaliacaoVitrineResponse> daVitrine(
            @PathVariable String subdominio, @PathVariable Long produtoId, @RequestParam(required = false) Integer nota,
            @RequestParam(defaultValue = "RECENTES") String ordem, Pageable pageable) {
        return PageResponse.of(service.daVitrine(subdominio, produtoId, nota, ordem, pageable));
    }

    @Operation(summary = "Resumo das avaliações: média, total e distribuição por nota (público)")
    @GetMapping("/vitrine/{subdominio}/produtos/{produtoId}/avaliacoes/resumo")
    public br.com.cactusdigital.erp.loja.dto.AvaliacoesResumoResponse resumo(
            @PathVariable String subdominio, @PathVariable Long produtoId) {
        return service.resumo(subdominio, produtoId);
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
