package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.BaixaBloqueioRequest;
import br.com.cactusdigital.erp.estoque.dto.BloqueioRequest;
import br.com.cactusdigital.erp.estoque.dto.BloqueioResponse;
import br.com.cactusdigital.erp.estoque.entity.SituacaoBloqueio;
import br.com.cactusdigital.erp.estoque.service.BloqueioEstoqueService;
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

@Tag(name = "Bloqueio de Estoque", description = "Bloqueio, quarentena e avaria de saldo")
@RestController
@RequestMapping("/api/v1/bloqueios")
@RequiredArgsConstructor
public class BloqueioEstoqueController {

    private final BloqueioEstoqueService service;

    @Operation(summary = "Listar bloqueios")
    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<BloqueioResponse> listar(
            @RequestParam(required = false) Long produtoId, @RequestParam(required = false) Long depositoId,
            @RequestParam(required = false) SituacaoBloqueio situacao, Pageable pageable) {
        return PageResponse.of(service.listar(produtoId, depositoId, situacao, pageable));
    }

    @Operation(summary = "Bloquear saldo disponível")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public BloqueioResponse bloquear(@Valid @RequestBody BloqueioRequest request) {
        return service.bloquear(request);
    }

    @Operation(summary = "Liberar (volta a ficar disponível)")
    @PostMapping("/{id}/liberar")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public BloqueioResponse liberar(@PathVariable Long id, @Valid @RequestBody BaixaBloqueioRequest request) {
        return service.liberar(id, request);
    }

    @Operation(summary = "Descartar como perda")
    @PostMapping("/{id}/descartar")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public BloqueioResponse descartar(@PathVariable Long id, @Valid @RequestBody BaixaBloqueioRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.descartar(id, request, jwt.getClaim("usuarioId"));
    }
}
