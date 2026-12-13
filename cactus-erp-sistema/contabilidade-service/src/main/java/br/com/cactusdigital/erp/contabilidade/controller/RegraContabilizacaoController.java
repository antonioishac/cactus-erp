package br.com.cactusdigital.erp.contabilidade.controller;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoResponse;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.service.RegraContabilizacaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Regras de Contabilização", description = "Regra evento de negócio -> conta débito/crédito da contabilização automática")
@RestController
@RequestMapping("/api/v1/regras-contabilizacao")
@RequiredArgsConstructor
public class RegraContabilizacaoController {

    private final RegraContabilizacaoService service;

    @Operation(summary = "Listar regras (paginado, filtros opcionais por evento e situação)")
    @ApiResponse(responseCode = "200", description = "Página de regras")
    @GetMapping
    @PreAuthorize("hasAuthority('CONTABIL_CONSULTAR')")
    public PageResponse<RegraContabilizacaoResponse> listar(
            @RequestParam Long empresaId,
            @RequestParam(required = false) EventoContabil evento,
            @RequestParam(required = false) Situacao situacao,
            Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, evento, situacao, pageable));
    }

    @Operation(summary = "Buscar regra por id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Regra encontrada"),
            @ApiResponse(responseCode = "404", description = "Regra não encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('CONTABIL_CONSULTAR')")
    public RegraContabilizacaoResponse buscarPorId(@PathVariable Long id) {
        return service.buscarPorId(id);
    }

    @Operation(summary = "Criar regra", description = "Uma regra por evento e empresa; contas precisam ser analíticas, da mesma empresa e diferentes entre si")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Regra criada"),
            @ApiResponse(responseCode = "409", description = "Já existe regra para este evento nesta empresa", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Contas inválidas", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping
    @PreAuthorize("hasAuthority('CONTABIL_GERENCIAR')")
    public ResponseEntity<RegraContabilizacaoResponse> criar(@Valid @RequestBody RegraContabilizacaoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Atualizar regra", description = "Empresa e evento são imutáveis")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Regra atualizada"),
            @ApiResponse(responseCode = "404", description = "Regra não encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Contas inválidas ou tentativa de trocar empresa/evento", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('CONTABIL_GERENCIAR')")
    public RegraContabilizacaoResponse atualizar(@PathVariable Long id, @Valid @RequestBody RegraContabilizacaoRequest request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Excluir regra", description = "Lançamentos já gerados não são afetados")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Regra excluída"),
            @ApiResponse(responseCode = "404", description = "Regra não encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('CONTABIL_GERENCIAR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
