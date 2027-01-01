package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.loja.dto.ConcluirDevolucaoRequest;
import br.com.cactusdigital.erp.loja.dto.DevolucaoResponse;
import br.com.cactusdigital.erp.loja.dto.RespostaDevolucaoRequest;
import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import br.com.cactusdigital.erp.loja.service.DevolucaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Devoluções")
@RestController
@RequestMapping("/api/v1/devolucoes")
@RequiredArgsConstructor
public class DevolucaoController {

    private final DevolucaoService service;

    @Operation(summary = "Listar devoluções", description = "Filtros opcionais: lojaId e situacao")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PageResponse<DevolucaoResponse> listar(
            @RequestParam(required = false) Long lojaId, @RequestParam(required = false) SituacaoDevolucao situacao,
            @PageableDefault(sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(service.listar(lojaId, situacao, pageable));
    }

    @Operation(summary = "Aprovar a devolução solicitada")
    @PostMapping("/{id}/aprovar")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public DevolucaoResponse aprovar(@PathVariable Long id, @Valid @RequestBody RespostaDevolucaoRequest request) {
        return service.aprovar(id, request.resposta());
    }

    @Operation(summary = "Recusar a devolução", description = "A justificativa é obrigatória e vai para o comprador")
    @PostMapping("/{id}/recusar")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public DevolucaoResponse recusar(@PathVariable Long id, @Valid @RequestBody RespostaDevolucaoRequest request) {
        return service.recusar(id, request.resposta());
    }

    @Operation(summary = "Concluir: mercadoria recebida", description = "Reembolsa (dinheiro ou vale-troca) ou dá saída do produto trocado; se pedido, repõe o estoque")
    @PostMapping("/{id}/concluir")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public DevolucaoResponse concluir(@PathVariable Long id, @Valid @RequestBody ConcluirDevolucaoRequest request) {
        return service.concluir(id, request.reporEstoque(), request.formaReembolso(), request.codigoRastreioTroca());
    }
}
