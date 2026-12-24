package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.producao.dto.CustoHistoricoResponse;
import br.com.cactusdigital.erp.producao.dto.CustoResponse;
import br.com.cactusdigital.erp.producao.dto.SimulacaoRequest;
import br.com.cactusdigital.erp.producao.dto.SimulacaoResponse;
import br.com.cactusdigital.erp.producao.service.CustoHistoricoService;
import br.com.cactusdigital.erp.producao.service.CustoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Custo previsto", description = "Explosão da ficha com custo médio, simulação e histórico")
@RestController
@RequestMapping("/api/v1/fichas/{id}/custo")
@RequiredArgsConstructor
public class CustoController {

    private final CustoService custoService;
    private final CustoHistoricoService historicoService;

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public CustoResponse calcular(@PathVariable Long id, @RequestParam(required = false) BigDecimal quantidade) {
        return custoService.calcular(id, quantidade != null && quantidade.signum() > 0 ? quantidade : null);
    }

    @PostMapping("/simular")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public SimulacaoResponse simular(@PathVariable Long id, @Valid @RequestBody SimulacaoRequest request) {
        return custoService.simular(id, request);
    }

    @PostMapping("/historico")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<CustoHistoricoResponse> registrar(@PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(historicoService.registrar(id));
    }

    @GetMapping("/historico")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public PageResponse<CustoHistoricoResponse> historico(@PathVariable Long id,
            @PageableDefault(sort = "dataCriacao", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(historicoService.listar(id, pageable));
    }
}
