package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.dto.ConciliacaoRodadaResponse;
import br.com.cactusdigital.erp.agentes.dto.ConciliacaoSugestaoResponse;
import br.com.cactusdigital.erp.agentes.dto.DecisaoRequest;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.service.ConciliacaoAssistidaService;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agentes/conciliacao")
@RequiredArgsConstructor
@Tag(name = "Conciliação bancária assistida", description = "O agente sugere pares extrato × lançamento; conciliar é decisão humana")
public class ConciliacaoAssistidaController {

    private final ConciliacaoAssistidaService servico;
    private final EscopoUsuario escopo;

    @PostMapping("/sugestoes/gerar")
    @PreAuthorize("hasAuthority('AGENTES_GERENCIAR') and hasAuthority('CAIXA_CONSULTAR')")
    @Operation(summary = "Gerar sugestões para uma conta", description = "Lê as pendências no financeiro, aplica as regras (valor, data, descrição) "
            + "e usa o modelo só para desempatar. Recalcula as sugestões ainda abertas da conta; as rejeitadas não voltam.")
    public ConciliacaoRodadaResponse gerar(@RequestParam Long contaBancariaId) {
        return servico.gerar(escopo.empresaId(), contaBancariaId);
    }

    @GetMapping("/sugestoes")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Listar sugestões", description = "Filtros por conta e situação; maior pontuação primeiro")
    public PageResponse<ConciliacaoSugestaoResponse> listar(@RequestParam(required = false) Long contaBancariaId,
            @RequestParam(required = false) SituacaoSugestao situacao, @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(servico.listar(escopo.empresaId(), contaBancariaId, situacao, pageable));
    }

    @GetMapping("/sugestoes/{id}")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    public ConciliacaoSugestaoResponse buscar(@PathVariable Long id) {
        return servico.buscar(escopo.empresaId(), id);
    }

    @PostMapping("/sugestoes/{id}/aceitar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR') and hasAuthority('CAIXA_MOVIMENTAR')")
    @Operation(summary = "Aceitar e conciliar", description = "Chama a conciliação do financeiro com o seu token. Se o financeiro recusar, a sugestão continua PROPOSTA.")
    public ConciliacaoSugestaoResponse aceitar(@PathVariable Long id) {
        return servico.aceitar(escopo.empresaId(), id, escopo.login());
    }

    @PostMapping("/sugestoes/{id}/rejeitar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR')")
    public ConciliacaoSugestaoResponse rejeitar(@PathVariable Long id, @Valid @RequestBody(required = false) DecisaoRequest pedido) {
        return servico.rejeitar(escopo.empresaId(), id, escopo.login(), pedido != null ? pedido.motivo() : null);
    }
}
