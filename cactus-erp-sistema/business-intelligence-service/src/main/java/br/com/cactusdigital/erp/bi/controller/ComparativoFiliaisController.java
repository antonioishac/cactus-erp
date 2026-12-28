package br.com.cactusdigital.erp.bi.controller;

import br.com.cactusdigital.erp.bi.dto.ComparativoFiliaisResponse;
import br.com.cactusdigital.erp.bi.service.ComparativoFiliaisService;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Comparativo de filiais")
@RestController
@RequestMapping("/api/v1/indicadores/filiais")
@RequiredArgsConstructor
public class ComparativoFiliaisController {

    private final ComparativoFiliaisService service;

    @Operation(summary = "Faturamento das filiais lado a lado",
            description = "Só as filiais em que o usuário tem BI_COMPARAR_FILIAIS. Default: mês atual até hoje")
    @ApiResponse(responseCode = "200", description = "Uma linha por filial")
    @GetMapping
    @PreAuthorize("hasAuthority('BI_CONSULTAR') and hasAuthority('BI_COMPARAR_FILIAIS')")
    public ComparativoFiliaisResponse comparar(@RequestParam(required = false) LocalDate dataInicio,
            @RequestParam(required = false) LocalDate dataFim, Authentication autenticacao) {
        return service.comparar(dataInicio != null ? dataInicio : LocalDate.now().withDayOfMonth(1),
                dataFim != null ? dataFim : LocalDate.now(), PermissaoCusto.podeVer(autenticacao));
    }
}
