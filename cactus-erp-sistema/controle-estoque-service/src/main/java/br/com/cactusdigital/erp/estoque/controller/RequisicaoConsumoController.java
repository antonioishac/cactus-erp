package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.ConsumoCentroCustoResponse;
import br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoRequest;
import br.com.cactusdigital.erp.estoque.dto.RequisicaoConsumoResponse;
import br.com.cactusdigital.erp.estoque.service.RequisicaoConsumoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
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

@Tag(name = "Consumo interno", description = "Requisição de material para uso próprio, por centro de custo")
@RestController
@RequestMapping("/api/v1/requisicoes-consumo")
@RequiredArgsConstructor
public class RequisicaoConsumoController {

    private final RequisicaoConsumoService service;

    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<RequisicaoConsumoResponse> listar(@RequestParam Long empresaId, Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, pageable));
    }

    @GetMapping("/resumo")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<ConsumoCentroCustoResponse> resumo(@RequestParam Long empresaId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return service.resumo(empresaId, de, ate);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public RequisicaoConsumoResponse solicitar(@Valid @RequestBody RequisicaoConsumoRequest request) {
        return service.solicitar(request);
    }

    @PostMapping("/{id}/atender")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public RequisicaoConsumoResponse atender(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.atender(id, jwt.getClaim("usuarioId"));
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public RequisicaoConsumoResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }
}
