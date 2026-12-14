package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.AnalyticsLojaResponse;
import br.com.cactusdigital.erp.loja.service.AnalyticsLojaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Analytics da loja")
@RestController
@RequestMapping("/api/v1/lojas/{lojaId}/analytics")
@RequiredArgsConstructor
public class AnalyticsLojaController {

    private final AnalyticsLojaService service;

    @Operation(summary = "Faturamento, ticket médio, conversão e mais vendidos (padrão: últimos 30 dias)")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public AnalyticsLojaResponse calcular(
            @PathVariable Long lojaId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return service.calcular(lojaId, de, ate);
    }
}
