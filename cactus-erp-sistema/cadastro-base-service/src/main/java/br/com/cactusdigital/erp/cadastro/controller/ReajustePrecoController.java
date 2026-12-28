package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.dto.ReajustePrecoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ReajustePrecoResponse;
import br.com.cactusdigital.erp.cadastro.service.ReajustePrecoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Reajuste de preços", description = "Reajuste percentual em massa do preço de venda, com prévia")
@RestController
@RequestMapping("/api/v1/produtos/reajuste-precos")
@RequiredArgsConstructor
public class ReajustePrecoController {

    private final ReajustePrecoService service;

    @Operation(summary = "Simular ou aplicar reajuste", description = "O preço vale para todas as filiais; o PDV recebe pelo cursor de sincronização")
    @PostMapping
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_EDITAR')")
    public ReajustePrecoResponse reajustar(@Valid @RequestBody ReajustePrecoRequest request) {
        return service.reajustar(request);
    }
}
