package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.EntregadorDtos.*;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import br.com.cactusdigital.erp.loja.service.EntregadorService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Entregadores")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class EntregadorController {

    private final EntregadorService service;

    @GetMapping("/entregadores")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<Response> listar(@RequestParam(required = false) Long lojaId) {
        return service.listar(lojaId);
    }

    @PostMapping("/entregadores")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Response criar(@Valid @RequestBody Request request) {
        return service.criar(request);
    }

    @PutMapping("/entregadores/{id}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Response atualizar(@PathVariable Long id, @Valid @RequestBody Request request) {
        return service.atualizar(id, request);
    }

    @PostMapping("/entregadores/{id}/link")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Link gerarLink(@PathVariable Long id, @Valid @RequestBody(required = false) LinkRequest request) {
        return service.gerarLink(id, request == null ? null : request.horas());
    }

    @DeleteMapping("/entregadores/{id}/link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public void revogarLink(@PathVariable Long id) {
        service.revogarLink(id);
    }

    @GetMapping("/entregadores/{id}/acerto")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public Acerto acerto(@PathVariable Long id) {
        return service.acerto(id);
    }

    @PostMapping("/entregadores/{id}/acerto")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Acerto fecharAcerto(@PathVariable Long id, @Valid @RequestBody FecharAcertoRequest request) {
        return service.fecharAcerto(id, request.pedidoIds(), request.contaBancariaId(), request.contaTaxaId());
    }

    @GetMapping("/pedidos/{id}/entregador")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public Atribuicao atribuicao(@PathVariable Long id) {
        return service.atribuicao(id);
    }

    @PutMapping("/pedidos/{id}/entregador")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Atribuicao atribuir(@PathVariable Long id, @RequestBody AtribuirRequest request) {
        return service.atribuir(id, request.entregadorId());
    }
}
