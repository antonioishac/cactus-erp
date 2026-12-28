package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.estoque.dto.IndicadoresEstoqueBaseResponse;
import br.com.cactusdigital.erp.estoque.service.IndicadoresEstoqueBaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Indicadores — Estoque", description = "Base agregada por empresa para o business-intelligence-service")
@RestController
@RequestMapping("/api/v1/indicadores/estoque")
@RequiredArgsConstructor
public class IndicadoresEstoqueBaseController {

    private final IndicadoresEstoqueBaseService service;

    @Operation(summary = "Base dos indicadores de estoque da empresa",
            description = "Depósitos ativos, inventários finalizados e perdas desde a data informada, em uma chamada")
    @GetMapping("/base")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public IndicadoresEstoqueBaseResponse base(@RequestParam Long empresaId, @RequestParam Instant de) {
        return service.montar(empresaId, de);
    }
}
