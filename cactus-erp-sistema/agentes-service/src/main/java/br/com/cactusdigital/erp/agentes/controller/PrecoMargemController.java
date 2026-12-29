package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.config.EscopoUsuario;
import br.com.cactusdigital.erp.agentes.dto.DecisaoRequest;
import br.com.cactusdigital.erp.agentes.dto.PrecoRodadaResponse;
import br.com.cactusdigital.erp.agentes.dto.PrecoSugestaoResponse;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Motivo;
import br.com.cactusdigital.erp.agentes.service.PrecoMargemService;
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
@RequestMapping("/api/v1/agentes/preco")
@RequiredArgsConstructor
@Tag(name = "Preço e margem assistidos", description = "O agente sugere reajuste ou promoção; alterar o preço é decisão humana")
public class PrecoMargemController {

    private final PrecoMargemService servico;
    private final EscopoUsuario escopo;

    @PostMapping("/sugestoes/gerar")
    @PreAuthorize("hasAuthority('AGENTES_GERENCIAR')")
    @Operation(summary = "Gerar sugestões de preço", description = "Lê custo, última compra, preço e estoque parado, aplica as regras de margem mínima, "
            + "teto de reajuste e arredondamento e recalcula as sugestões abertas; as rejeitadas não voltam. O modelo só comenta.")
    public PrecoRodadaResponse gerar() {
        return servico.gerar(escopo.empresaId());
    }

    @PostMapping("/sugestoes/gerar-por-ficha")
    @PreAuthorize("hasAuthority('AGENTES_GERENCIAR') and hasAuthority('PRODUCAO_CONSULTAR') and hasAuthority('CUSTO_CONSULTAR')")
    @Operation(summary = "Gerar sugestões a partir das fichas técnicas", description = "Lê os alertas de margem do producao-service "
            + "para o perfil de preço; o preço vem do perfil e o modelo só comenta. Nada muda de preço sozinho.")
    public PrecoRodadaResponse gerarPorFicha(@RequestParam Long perfilId) {
        return servico.gerarPorFicha(escopo.empresaId(), perfilId);
    }

    @GetMapping("/sugestoes")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Listar sugestões de preço", description = "Filtros por situação, tipo (CUSTO_SUBIU, MARGEM_BAIXA, ESTOQUE_PARADO) e produto")
    public PageResponse<PrecoSugestaoResponse> listar(@RequestParam(required = false) SituacaoSugestao situacao,
            @RequestParam(required = false) Motivo tipo, @RequestParam(required = false) Long produtoId,
            @PageableDefault(size = 20) Pageable pageable) {
        return PageResponse.of(servico.listar(escopo.empresaId(), situacao, tipo, produtoId, pageable));
    }

    @GetMapping("/sugestoes/{id}")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    public PrecoSugestaoResponse buscar(@PathVariable Long id) {
        return servico.buscar(escopo.empresaId(), id);
    }

    @PostMapping("/sugestoes/{id}/aceitar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR') and hasAuthority('CADASTRO_PRODUTO_EDITAR')")
    @Operation(summary = "Aceitar e alterar o preço", description = "Chama o cadastro com o seu token; o PDV recebe o preço pela sincronização. "
            + "Se o cadastro recusar, a sugestão continua PROPOSTA.")
    public PrecoSugestaoResponse aceitar(@PathVariable Long id) {
        return servico.aceitar(escopo.empresaId(), id, escopo.login());
    }

    @PostMapping("/sugestoes/{id}/rejeitar")
    @PreAuthorize("hasAuthority('AGENTES_DECIDIR')")
    public PrecoSugestaoResponse rejeitar(@PathVariable Long id, @Valid @RequestBody(required = false) DecisaoRequest pedido) {
        return servico.rejeitar(escopo.empresaId(), id, escopo.login(), pedido != null ? pedido.motivo() : null);
    }
}
