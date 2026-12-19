package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.dto.DecisaoRequest;
import br.com.cactusdigital.erp.agentes.dto.LoteRequest;
import br.com.cactusdigital.erp.agentes.dto.LoteResultado;
import br.com.cactusdigital.erp.agentes.dto.PropostaResponse;
import br.com.cactusdigital.erp.agentes.entity.SituacaoProposta;
import br.com.cactusdigital.erp.agentes.service.PropostaService;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agentes/propostas")
@RequiredArgsConstructor
@Tag(name = "Propostas dos agentes", description = "Fila de aprovação: o agente propõe, o humano decide")
public class PropostasController {

    private final PropostaService servico;
    private final EscopoUsuario escopo;

    @GetMapping
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Listar propostas da empresa", description = "Filtros por agente e situação; mais recentes primeiro")
    public PageResponse<PropostaResponse> listar(@RequestParam(required = false) String agente,
            @RequestParam(required = false) SituacaoProposta situacao, @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(servico.listar(escopo.empresaId(), agente, situacao, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    public PropostaResponse buscar(@PathVariable Long id) {
        return servico.buscar(escopo.empresaId(), id);
    }

    @GetMapping("/{id}/anexo")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Pré-visualização do arquivo gerado pelo agente (ex.: foto tratada)")
    public ResponseEntity<byte[]> anexo(@PathVariable Long id) {
        return servico.anexo(escopo.empresaId(), id)
                .map(a -> ResponseEntity.ok().contentType(MediaType.parseMediaType(a.getContentType()))
                        .cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff").body(a.getConteudo()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/aprovar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR')")
    @Operation(summary = "Aprovar e aplicar", description = "Aplica pelo serviço de destino. Se falhar a proposta fica FALHOU e pode ser tentada de novo.")
    public PropostaResponse aprovar(@PathVariable Long id) {
        return servico.aprovar(escopo.empresaId(), id, escopo.login());
    }

    @PostMapping("/{id}/rejeitar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR')")
    public PropostaResponse rejeitar(@PathVariable Long id, @Valid @RequestBody(required = false) DecisaoRequest pedido) {
        return servico.rejeitar(escopo.empresaId(), id, escopo.login(), pedido != null ? pedido.motivo() : null);
    }

    @PostMapping("/{id}/reverter")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR')")
    @Operation(summary = "Desfazer uma proposta já aplicada")
    public PropostaResponse reverter(@PathVariable Long id, @Valid @RequestBody(required = false) DecisaoRequest pedido) {
        return servico.reverter(escopo.empresaId(), id, escopo.login(), pedido != null ? pedido.motivo() : null);
    }

    @PostMapping("/aprovar-lote")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR')")
    @Operation(summary = "Aprovar várias de uma vez (até 200)")
    public LoteResultado aprovarLote(@Valid @RequestBody LoteRequest pedido) {
        return servico.aprovarLote(escopo.empresaId(), pedido.ids(), escopo.login());
    }
}
