package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.PontoReposicaoRequest;
import br.com.cactusdigital.erp.estoque.dto.PontoReposicaoResponse;
import br.com.cactusdigital.erp.estoque.dto.ReposicaoDepositoResponse;
import br.com.cactusdigital.erp.estoque.service.PontoReposicaoService;
import br.com.cactusdigital.erp.estoque.service.RelatorioEstoqueNomesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Ponto de reposição", description = "Mínimo, máximo e ponto de pedido por produto x depósito")
@RestController
@RequestMapping("/api/v1/pontos-reposicao")
@RequiredArgsConstructor
public class PontoReposicaoController {

    private final PontoReposicaoService service;
    private final RelatorioEstoqueNomesService nomesService;

    @Operation(summary = "Listar parâmetros por depósito")
    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<PontoReposicaoResponse> listar(
            @RequestParam Long empresaId, @RequestParam(required = false) Long depositoId,
            @RequestParam(required = false) Long produtoId, Pageable pageable) {
        return PageResponse.of(nomesService.pontos(service.listar(empresaId, depositoId, produtoId, pageable)));
    }

    @Operation(summary = "Lista de reposição", description = "Produtos no ponto de pedido ou abaixo, por depósito")
    @GetMapping("/reposicao")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<ReposicaoDepositoResponse> reposicao(
            @RequestParam Long empresaId, @RequestParam(required = false) Long depositoId) {
        return nomesService.abaixoDoPonto(service.reposicao(empresaId, depositoId).stream().limit(500).toList());
    }

    @Operation(summary = "Transferir antes de comprar", description = "Sobra das outras filiais do usuário para "
            + "cada item da lista de reposição")
    @GetMapping("/reposicao/entre-filiais")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<br.com.cactusdigital.erp.estoque.dto.SugestaoTransferenciaResponse> entreFiliais(
            @RequestParam Long empresaId, @RequestParam(required = false) Long depositoId) {
        return service.entreFiliais(empresaId, depositoId);
    }

    @Operation(summary = "Definir mínimo, máximo e ponto de pedido")
    @PutMapping("/produto/{produtoId}/deposito/{depositoId}")
    @PreAuthorize("hasAuthority('ESTOQUE_GERENCIAR')")
    public PontoReposicaoResponse salvar(@PathVariable Long produtoId, @PathVariable Long depositoId,
            @Valid @RequestBody PontoReposicaoRequest request) {
        return service.salvar(produtoId, depositoId, request);
    }

    @Operation(summary = "Remover parâmetros (volta a valer o mínimo do produto)")
    @DeleteMapping("/produto/{produtoId}/deposito/{depositoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ESTOQUE_GERENCIAR')")
    public void excluir(@PathVariable Long produtoId, @PathVariable Long depositoId) {
        service.excluir(produtoId, depositoId);
    }
}
