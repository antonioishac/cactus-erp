package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.estoque.dto.FechamentoEstoqueRequest;
import br.com.cactusdigital.erp.estoque.dto.FechamentoEstoqueResponse;
import br.com.cactusdigital.erp.estoque.service.FechamentoEstoqueService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Fechamento de estoque", description = "Trava estornos e inventários de período já contabilizado")
@RestController
@RequestMapping("/api/v1/fechamentos")
@RequiredArgsConstructor
public class FechamentoEstoqueController {

    private final FechamentoEstoqueService service;

    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<FechamentoEstoqueResponse> historico(@RequestParam Long empresaId) {
        return service.historico(empresaId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ESTOQUE_GERENCIAR')")
    public FechamentoEstoqueResponse fechar(@Valid @RequestBody FechamentoEstoqueRequest request) {
        return service.fechar(request);
    }
}
