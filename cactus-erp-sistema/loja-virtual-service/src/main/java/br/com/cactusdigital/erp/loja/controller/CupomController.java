package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.loja.dto.CupomRequest;
import br.com.cactusdigital.erp.loja.dto.CupomResponse;
import br.com.cactusdigital.erp.loja.service.CupomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Cupons", description = "Cupons de desconto por loja (gestão pelo lojista/staff); o resgate acontece no checkout")
@RestController
@RequestMapping("/api/v1/cupons")
@RequiredArgsConstructor
public class CupomController {

    private final CupomService service;

    @Operation(summary = "Listar cupons", description = "Filtra por lojaId (opcional)")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PageResponse<CupomResponse> listar(@RequestParam(required = false) Long lojaId, Pageable pageable) {
        return PageResponse.of(service.listar(lojaId, pageable));
    }

    @Operation(summary = "Criar cupom", description = "Código único por loja (gravado em maiúsculas); percentual até 100")
    @PostMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<CupomResponse> criar(@Valid @RequestBody CupomRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Ativar ou inativar cupom")
    @PatchMapping("/{id}/situacao")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public CupomResponse alterarSituacao(@PathVariable Long id, @RequestParam Situacao situacao) {
        return service.alterarSituacao(id, situacao);
    }
}
