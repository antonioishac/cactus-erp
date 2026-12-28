package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.FidelidadeDtos;
import br.com.cactusdigital.erp.loja.service.FidelidadeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Fidelidade do comprador (público)")
@RestController
@RequestMapping("/api/v1/vitrine/{subdominio}/fidelidade")
@RequiredArgsConstructor
public class FidelidadeVitrineController {

    private static final String SESSAO = "X-Sessao-Cliente";

    private final FidelidadeService service;

    @GetMapping("/programa")
    public FidelidadeDtos.Programa programa(@PathVariable String subdominio) {
        return service.programaPublico(subdominio);
    }

    @GetMapping
    public FidelidadeDtos.Saldo saldo(@PathVariable String subdominio,
            @RequestHeader(value = SESSAO, required = false) String sessao) {
        return service.saldo(subdominio, sessao);
    }

    @PostMapping("/resgatar-pontos")
    public FidelidadeDtos.Saldo resgatar(@PathVariable String subdominio,
            @RequestHeader(value = SESSAO, required = false) String sessao, @Valid @RequestBody FidelidadeDtos.Resgate request) {
        return service.resgatar(subdominio, sessao, request.pontos());
    }
}
