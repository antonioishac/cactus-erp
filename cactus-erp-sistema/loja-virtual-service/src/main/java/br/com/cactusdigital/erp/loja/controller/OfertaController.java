package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.dto.OfertaDtos.Request;
import br.com.cactusdigital.erp.loja.dto.OfertaDtos.Response;
import br.com.cactusdigital.erp.loja.service.OfertaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Ofertas", description = "Preço por dia/horário e combos")
@RestController
@RequestMapping("/api/v1/ofertas")
@RequiredArgsConstructor
public class OfertaController {

    private final OfertaService service;

    @Operation(summary = "Listar ofertas da loja")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<Response> listar(@RequestParam(required = false) Long lojaId) {
        return service.listar(lojaId);
    }

    @Operation(summary = "Criar oferta")
    @PostMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ResponseEntity<Response> criar(@Valid @RequestBody Request request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Editar oferta")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Response atualizar(@PathVariable Long id, @Valid @RequestBody Request request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Ativar ou inativar oferta")
    @PatchMapping("/{id}/situacao")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Response alterarSituacao(@PathVariable Long id, @RequestParam Situacao situacao) {
        return service.alterarSituacao(id, situacao);
    }
}
