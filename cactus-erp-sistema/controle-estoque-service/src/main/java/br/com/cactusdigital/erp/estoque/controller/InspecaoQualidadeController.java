package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.DecisaoInspecaoRequest;
import br.com.cactusdigital.erp.estoque.dto.InspecaoResponse;
import br.com.cactusdigital.erp.estoque.dto.PlanoInspecaoRequest;
import br.com.cactusdigital.erp.estoque.dto.PlanoInspecaoResponse;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInspecao;
import br.com.cactusdigital.erp.estoque.service.InspecaoQualidadeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Controle de qualidade", description = "Plano de inspeção por produto e inspeção das entradas em quarentena")
@RestController
@RequestMapping("/api/v1/qualidade")
@RequiredArgsConstructor
public class InspecaoQualidadeController {

    private final InspecaoQualidadeService service;

    @GetMapping("/planos")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<PlanoInspecaoResponse> planos(@RequestParam Long empresaId,
            @PageableDefault(sort = "id") Pageable pageable) {
        return PageResponse.of(service.planos(empresaId, pageable));
    }

    @PutMapping("/planos")
    @PreAuthorize("hasAuthority('ESTOQUE_GERENCIAR')")
    public PlanoInspecaoResponse salvar(@Valid @RequestBody PlanoInspecaoRequest request) {
        return service.salvar(request);
    }

    @GetMapping("/inspecoes")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<InspecaoResponse> listar(@RequestParam Long empresaId,
            @RequestParam(required = false) SituacaoInspecao situacao,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, situacao, pageable));
    }

    @PostMapping("/inspecoes/{id}/aprovar")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public InspecaoResponse aprovar(@PathVariable Long id, @Valid @RequestBody DecisaoInspecaoRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.aprovar(id, request, jwt.getClaim("usuarioId"));
    }

    @PostMapping("/inspecoes/{id}/reprovar")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public InspecaoResponse reprovar(@PathVariable Long id, @Valid @RequestBody DecisaoInspecaoRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return service.reprovar(id, request, jwt.getClaim("usuarioId"));
    }
}
