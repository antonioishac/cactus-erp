package br.com.cactusdigital.erp.contabilidade.controller;

import br.com.cactusdigital.erp.contabilidade.dto.OrcamentoDtos.Linha;
import br.com.cactusdigital.erp.contabilidade.dto.OrcamentoDtos.Request;
import br.com.cactusdigital.erp.contabilidade.service.OrcamentoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.YearMonth;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Orçamento", description = "Orçado × realizado por conta e centro de custo")
@RestController
@RequestMapping("/api/v1/orcamentos")
@RequiredArgsConstructor
public class OrcamentoController {

    private final OrcamentoService service;

    @GetMapping("/comparativo")
    @PreAuthorize("hasAuthority('CONTABIL_CONSULTAR')")
    public List<Linha> comparativo(
            @RequestParam Long empresaId,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth mesInicio,
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth mesFim,
            @RequestParam(required = false) Long centroCustoId) {
        return service.comparar(empresaId, mesInicio, mesFim, centroCustoId);
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('CONTABIL_GERENCIAR')")
    public void definir(@Valid @RequestBody Request request) {
        service.definir(request);
    }
}
