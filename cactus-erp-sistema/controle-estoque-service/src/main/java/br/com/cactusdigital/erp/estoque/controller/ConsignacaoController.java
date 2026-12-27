package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.ConsignacaoBaixaRequest;
import br.com.cactusdigital.erp.estoque.dto.ConsignacaoRequest;
import br.com.cactusdigital.erp.estoque.dto.ConsignacaoResponse;
import br.com.cactusdigital.erp.estoque.entity.TipoConsignacao;
import br.com.cactusdigital.erp.estoque.service.ConsignacaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Consignação", description = "Estoque em poder de terceiros e consignado recebido")
@RestController
@RequestMapping("/api/v1/consignacoes")
@RequiredArgsConstructor
public class ConsignacaoController {

    private final ConsignacaoService service;

    @Operation(summary = "Listar consignações")
    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<ConsignacaoResponse> listar(@RequestParam(required = false) TipoConsignacao tipo, Pageable pageable) {
        return PageResponse.of(service.listar(tipo, pageable));
    }

    @Operation(summary = "Abrir remessa ou recebimento em consignação")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public ConsignacaoResponse abrir(@Valid @RequestBody ConsignacaoRequest request, @AuthenticationPrincipal Jwt jwt) {
        return service.abrir(request, jwt.getClaim("usuarioId"));
    }

    @Operation(summary = "Devolução")
    @PostMapping("/{id}/devolver")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public ConsignacaoResponse devolver(@PathVariable Long id, @Valid @RequestBody ConsignacaoBaixaRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.devolver(id, request.quantidade(), jwt.getClaim("usuarioId"));
    }

    @Operation(summary = "Acerto (vendido pelo terceiro ou comprado de quem consignou)")
    @PostMapping("/{id}/acertar")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public ConsignacaoResponse acertar(@PathVariable Long id, @Valid @RequestBody ConsignacaoBaixaRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.acertar(id, request.quantidade(), jwt.getClaim("usuarioId"));
    }
}
