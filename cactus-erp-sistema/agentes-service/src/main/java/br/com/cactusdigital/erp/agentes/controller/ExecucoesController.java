package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.dto.ExecucaoResponse;
import br.com.cactusdigital.erp.agentes.service.ExecucaoService;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agentes/execucoes")
@RequiredArgsConstructor
@Tag(name = "Execuções dos agentes")
public class ExecucoesController {

    private final ExecucaoService execucao;
    private final EscopoUsuario escopo;

    @GetMapping
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Histórico de execuções da empresa, com custo em tokens")
    public PageResponse<ExecucaoResponse> listar(@RequestParam(required = false) String agente,
            @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(execucao.listar(escopo.empresaId(), agente, pageable));
    }
}
