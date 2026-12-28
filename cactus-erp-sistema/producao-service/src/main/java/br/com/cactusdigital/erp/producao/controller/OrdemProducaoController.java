package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.producao.dto.ApontamentoRequest;
import br.com.cactusdigital.erp.producao.dto.ApontamentoResponse;
import br.com.cactusdigital.erp.producao.dto.OrdemRequest;
import br.com.cactusdigital.erp.producao.dto.OrdemResponse;
import br.com.cactusdigital.erp.producao.dto.ProducaoProdutoResponse;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import br.com.cactusdigital.erp.producao.service.ApontamentoService;
import br.com.cactusdigital.erp.producao.service.OrdemProducaoService;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import jakarta.validation.Valid;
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

@Tag(name = "Ordem de produção", description = "Estados, empenho, apontamento, estorno e custo real")
@RestController
@RequestMapping("/api/v1/ordens")
@RequiredArgsConstructor
public class OrdemProducaoController {

    private final OrdemProducaoService service;
    private final ApontamentoService apontamentos;

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public PageResponse<OrdemResponse> listar(@RequestParam Long empresaId,
            @RequestParam(required = false) SituacaoOrdem situacao, @RequestParam(required = false) Long produtoId,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, situacao, produtoId, pageable));
    }

    @GetMapping("/producao-por-produto")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public List<ProducaoProdutoResponse> producaoPorProduto(@RequestParam Long empresaId, @RequestParam Instant desde) {
        return service.producaoPorProduto(empresaId, desde);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public OrdemResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @GetMapping("/{id}/disponibilidade")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public List<br.com.cactusdigital.erp.producao.dto.DisponibilidadeResponse> disponibilidade(@PathVariable Long id) {
        return service.disponibilidade(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<OrdemResponse> criar(@Valid @RequestBody OrdemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @PostMapping("/{id}/liberar")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public OrdemResponse liberar(@PathVariable Long id) {
        return service.liberar(id);
    }

    @PostMapping("/{id}/concluir")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public OrdemResponse concluir(@PathVariable Long id) {
        return service.concluir(id);
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public OrdemResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }

    @PostMapping("/{id}/apontamentos")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<ApontamentoResponse> apontar(@PathVariable Long id, @Valid @RequestBody ApontamentoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(apontamentos.apontar(id, request));
    }

    @PostMapping("/{id}/apontamentos/{apontamentoId}/reprocessar")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ApontamentoResponse reprocessar(@PathVariable Long id, @PathVariable Long apontamentoId) {
        return apontamentos.reprocessar(id, apontamentoId);
    }

    @PostMapping("/{id}/apontamentos/{apontamentoId}/estornar")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ApontamentoResponse estornar(@PathVariable Long id, @PathVariable Long apontamentoId) {
        return apontamentos.estornar(id, apontamentoId);
    }
}
