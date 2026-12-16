package br.com.cactusdigital.erp.mobile.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.mobile.dto.AlertaHistoricoResponse;
import br.com.cactusdigital.erp.mobile.dto.SincronizacaoResultado;
import br.com.cactusdigital.erp.mobile.dto.SincronizarAlertasRequest;
import br.com.cactusdigital.erp.mobile.service.AlertaHistoricoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/alertas")
@Tag(name = "Alertas do celular", description = "Histórico de alertas por empresa, com marca de leitura por usuário")
public class AlertaHistoricoController {

    private final AlertaHistoricoService service;

    public AlertaHistoricoController(AlertaHistoricoService service) {
        this.service = service;
    }

    @PostMapping("/sincronizar")
    @Operation(summary = "Registrar o que o usuário está vendo agora",
            description = "Cria, atualiza, reabre e resolve alertas da empresa ativa (do token). 422 se o token não traz empresa.")
    public SincronizacaoResultado sincronizar(@Valid @RequestBody SincronizarAlertasRequest pedido) {
        return service.sincronizar(pedido);
    }

    @GetMapping
    @Operation(summary = "Listar o histórico da empresa ativa", description = "Mais recentes primeiro; por padrão só os ainda ativos.")
    public PageResponse<AlertaHistoricoResponse> listar(
            @RequestParam(required = false) String tipo,
            @RequestParam(defaultValue = "false") boolean incluirResolvidos,
            @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(service.listar(tipo, incluirResolvidos, pageable));
    }

    @PatchMapping("/{id}/leitura")
    @Operation(summary = "Marcar um alerta como lido pelo usuário do token")
    public AlertaHistoricoResponse marcarLido(@PathVariable Long id) {
        return service.marcarLido(id);
    }
}
