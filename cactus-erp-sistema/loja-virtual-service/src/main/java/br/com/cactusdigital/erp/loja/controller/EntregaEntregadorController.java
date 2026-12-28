package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.EntregadorDtos.EntregarRequest;
import br.com.cactusdigital.erp.loja.dto.EntregadorDtos.Painel;
import br.com.cactusdigital.erp.loja.service.EntregadorService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Página do entregador (token do link)")
@RestController
@RequestMapping("/api/v1/entregas/{token}")
@RequiredArgsConstructor
public class EntregaEntregadorController {

    private final EntregadorService service;

    @GetMapping
    public Painel painel(@PathVariable String token) {
        return service.painel(token);
    }

    @PostMapping("/pedidos/{id}/saiu")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saiu(@PathVariable String token, @PathVariable Long id) {
        service.saiu(token, id);
    }

    @PostMapping("/pedidos/{id}/entregue")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void entregue(@PathVariable String token, @PathVariable Long id, @Valid @RequestBody EntregarRequest request) {
        service.entregar(token, id, request.codigo());
    }
}
