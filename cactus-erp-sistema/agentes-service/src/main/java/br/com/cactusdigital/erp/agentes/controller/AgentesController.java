package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.dto.AgenteConfigRequest;
import br.com.cactusdigital.erp.agentes.dto.AgenteEmpresaRequest;
import br.com.cactusdigital.erp.agentes.dto.AgenteEmpresaResponse;
import br.com.cactusdigital.erp.agentes.dto.AgenteResponse;
import br.com.cactusdigital.erp.agentes.dto.ExecucaoResponse;
import br.com.cactusdigital.erp.agentes.entity.OrigemExecucao;
import br.com.cactusdigital.erp.agentes.service.ConfiguracaoAgentesService;
import br.com.cactusdigital.erp.agentes.service.ExecucaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.concurrent.Executor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agentes")
@Tag(name = "Agentes de IA", description = "Central de Agentes: liga/desliga, ajuste e execução")
public class AgentesController {

    private final ConfiguracaoAgentesService configuracao;
    private final ExecucaoService execucao;
    private final EscopoUsuario escopo;
    private final Executor executor;

    public AgentesController(ConfiguracaoAgentesService configuracao, ExecucaoService execucao, EscopoUsuario escopo,
            @Qualifier("agentesExecutor") Executor executor) {
        this.configuracao = configuracao;
        this.execucao = execucao;
        this.escopo = escopo;
        this.executor = executor;
    }

    @GetMapping("/empresa")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "IA da empresa ativa", description = "Chave geral, perfil de modelo, limite e consumo de tokens do mês")
    public AgenteEmpresaResponse empresa() {
        return configuracao.empresaResponse(escopo.empresaId());
    }

    @PutMapping("/empresa")
    @PreAuthorize("hasAuthority('AGENTES_GERENCIAR')")
    @Operation(summary = "Ligar/desligar a IA da empresa", description = "Sem a IA ligada nenhum agente roda: o plano funciona com ou sem IA")
    public AgenteEmpresaResponse atualizarEmpresa(@Valid @RequestBody AgenteEmpresaRequest pedido) {
        return configuracao.atualizarEmpresa(escopo.empresaId(), pedido);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Agentes disponíveis, com ajuste e contagem de propostas da empresa")
    public List<AgenteResponse> listar() {
        return configuracao.listar(escopo.empresaId());
    }

    @PutMapping("/{codigo}/config")
    @PreAuthorize("hasAuthority('AGENTES_GERENCIAR')")
    @Operation(summary = "Ajustar um agente (ligado, política, confiança mínima, modelo)")
    public AgenteResponse ajustar(@PathVariable String codigo, @Valid @RequestBody AgenteConfigRequest pedido) {
        return configuracao.atualizarAgente(escopo.empresaId(), codigo, pedido);
    }

    @PostMapping("/{codigo}/executar")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('AGENTES_GERENCIAR')")
    @Operation(summary = "Disparar uma rodada agora", description = "Responde 202 com a execução em andamento; acompanhe em GET /execucoes")
    public ExecucaoResponse executar(@PathVariable String codigo) {
        var aberta = execucao.preparar(escopo.empresaId(), codigo, OrigemExecucao.MANUAL);
        executor.execute(() -> execucao.processar(aberta.getId()));
        return ExecucaoResponse.de(aberta);
    }
}
