package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.dto.DecisaoRequest;
import br.com.cactusdigital.erp.agentes.dto.QualidadeRodadaResponse;
import br.com.cactusdigital.erp.agentes.dto.QualidadeSugestaoResponse;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade;
import br.com.cactusdigital.erp.agentes.service.QualidadeCadastroService;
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
@RequestMapping("/api/v1/agentes/qualidade-cadastro")
@RequiredArgsConstructor
@Tag(name = "Qualidade de cadastro assistida", description = "O agente aponta e sugere correção no cadastro de produtos; corrigir é decisão humana e duplicados nunca são mesclados")
public class QualidadeCadastroController {

    private final QualidadeCadastroService servico;
    private final EscopoUsuario escopo;

    @PostMapping("/sugestoes/gerar")
    @PreAuthorize("hasAuthority('AGENTES_GERENCIAR')")
    @Operation(summary = "Gerar sugestões de qualidade", description = "Varre os produtos ativos (NCM, GTIN, descrição, unidade, categoria, marca e duplicados) por regras e "
            + "recalcula as sugestões abertas; as rejeitadas não voltam. O modelo só entra em categoria, marca e descrição ilegível, com teto de custo.")
    public QualidadeRodadaResponse gerar() {
        return servico.gerar(escopo.empresaId());
    }

    @GetMapping("/sugestoes")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Listar sugestões de qualidade", description = "Filtros por situação, tipo (NCM_INVALIDO, GTIN_INVALIDO, DESCRICAO_FORA_PADRAO, UNIDADE_INCOERENTE, "
            + "DUPLICADO_PROVAVEL, SEM_CATEGORIA, SEM_MARCA) e produto")
    public PageResponse<QualidadeSugestaoResponse> listar(@RequestParam(required = false) SituacaoSugestao situacao,
            @RequestParam(required = false) ProblemaQualidade tipo, @RequestParam(required = false) Long produtoId,
            @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(servico.listar(escopo.empresaId(), situacao, tipo, produtoId, pageable));
    }

    @GetMapping("/sugestoes/{id}")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    public QualidadeSugestaoResponse buscar(@PathVariable Long id) {
        return servico.buscar(escopo.empresaId(), id);
    }

    @PostMapping("/sugestoes/{id}/aceitar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR') and hasAuthority('CADASTRO_PRODUTO_EDITAR')")
    @Operation(summary = "Aceitar e corrigir o cadastro", description = "Chama o cadastro com o seu token; o PDV recebe a correção pela sincronização. Alertas sem correção "
            + "(duplicados, GTIN sem conserto) não se aceitam, só se dispensam. Se o cadastro recusar, a sugestão continua PROPOSTA.")
    public QualidadeSugestaoResponse aceitar(@PathVariable Long id) {
        return servico.aceitar(escopo.empresaId(), id, escopo.login());
    }

    @PostMapping("/sugestoes/{id}/rejeitar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR')")
    @Operation(summary = "Rejeitar ou dispensar a sugestão")
    public QualidadeSugestaoResponse rejeitar(@PathVariable Long id, @Valid @RequestBody(required = false) DecisaoRequest pedido) {
        return servico.rejeitar(escopo.empresaId(), id, escopo.login(), pedido != null ? pedido.motivo() : null);
    }
}
