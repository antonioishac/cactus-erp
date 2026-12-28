package br.com.cactusdigital.erp.bi.controller;

import br.com.cactusdigital.erp.bi.dto.MetaVendaRequest;
import br.com.cactusdigital.erp.bi.dto.PainelVendasResponse;
import br.com.cactusdigital.erp.bi.service.PainelVendasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Painel de vendas", description = "Vendas do dia e do mês, comparação, projeção e meta mensal por empresa")
@RestController
@RequestMapping("/api/v1/indicadores/painel")
@RequiredArgsConstructor
public class PainelVendasController {

    private final PainelVendasService service;

    @Operation(summary = "Painel de vendas da empresa", description = "Default: hoje. Valores líquidos da última carga do BI")
    @GetMapping
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public PainelVendasResponse painel(@RequestParam Long empresaId, @RequestParam(required = false) LocalDate data) {
        return service.painel(empresaId, data != null ? data : LocalDate.now());
    }

    @Operation(summary = "Define a meta mensal de venda da empresa")
    @PutMapping("/meta")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('BI_GERENCIAR')")
    public void definirMeta(@Valid @RequestBody MetaVendaRequest request) {
        service.definirMeta(request);
    }
}
