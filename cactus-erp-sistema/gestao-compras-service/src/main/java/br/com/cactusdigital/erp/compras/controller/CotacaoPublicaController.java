package br.com.cactusdigital.erp.compras.controller;

import br.com.cactusdigital.erp.compras.dto.CotacaoPublicaResponse;
import br.com.cactusdigital.erp.compras.dto.CotacaoRespostaRequest;
import br.com.cactusdigital.erp.compras.service.CotacaoLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Cotação (fornecedor)", description = "Sem login: a credencial é o token do link")
@RestController
@RequestMapping("/api/v1/publico/cotacao/{token}")
@RequiredArgsConstructor
public class CotacaoPublicaController {

    private final CotacaoLinkService service;

    @Operation(summary = "Ver a própria cotação")
    @GetMapping
    public CotacaoPublicaResponse consultar(@PathVariable String token) {
        return service.consultar(token);
    }

    @Operation(summary = "Responder preços")
    @PostMapping
    public CotacaoPublicaResponse responder(@PathVariable String token, @Valid @RequestBody CotacaoRespostaRequest request) {
        return service.responder(token, request);
    }
}
