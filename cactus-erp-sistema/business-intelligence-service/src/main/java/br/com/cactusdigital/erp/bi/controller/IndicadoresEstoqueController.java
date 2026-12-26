package br.com.cactusdigital.erp.bi.controller;

import br.com.cactusdigital.erp.bi.dto.IndicadoresEstoqueResponse;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import br.com.cactusdigital.erp.bi.service.IndicadoresEstoqueService;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Indicadores de estoque", description = "Giro, cobertura, ruptura, acuracidade, perdas e valorização")
@RestController
@RequestMapping("/api/v1/indicadores/estoque")
@RequiredArgsConstructor
public class IndicadoresEstoqueController {

    private final IndicadoresEstoqueService service;

    @GetMapping
    @PreAuthorize("hasAuthority('BI_CONSULTAR') and hasAuthority('ESTOQUE_CONSULTAR')")
    public IndicadoresEstoqueResponse consultar(@RequestParam Long empresaId,
            @RequestParam(defaultValue = "MES") PeriodoMaisVendidos periodo,
            @RequestParam(required = false) LocalDate data,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String token, Authentication autenticacao) {
        return service.consultar(empresaId, periodo, data, PermissaoCusto.podeVer(autenticacao), token);
    }
}
