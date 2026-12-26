package br.com.cactusdigital.erp.bi.controller;

import br.com.cactusdigital.erp.bi.dto.IndicadoresProducaoResponse;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import br.com.cactusdigital.erp.bi.service.IndicadoresProducaoService;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Indicadores de produção", description = "CMV, margem por produto, refugo, rendimento e desvio de custo")
@RestController
@RequestMapping("/api/v1/indicadores/producao")
@RequiredArgsConstructor
public class IndicadoresProducaoController {

    private final IndicadoresProducaoService service;

    @GetMapping
    @PreAuthorize("hasAuthority('BI_CONSULTAR') and hasAuthority('PRODUCAO_CONSULTAR')")
    public IndicadoresProducaoResponse consultar(@RequestParam Long empresaId,
            @RequestParam(defaultValue = "MES") PeriodoMaisVendidos periodo,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String token, Authentication autenticacao) {
        return service.consultar(empresaId, periodo, PermissaoCusto.podeVer(autenticacao), token);
    }
}
