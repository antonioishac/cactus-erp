package br.com.cactusdigital.erp.contabilidade.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.contabilidade.dto.EventoPendenteResponse;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilResponse;
import br.com.cactusdigital.erp.contabilidade.dto.ReprocessamentoResponse;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.service.EventoPendenteService;
import br.com.cactusdigital.erp.contabilidade.service.RecepcaoEventoContabilService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Pendências de Contabilização", description = "Eventos de negócio que o motor ainda não conseguiu contabilizar")
@RestController
@RequestMapping("/api/v1/contabilizacao/pendencias")
@RequiredArgsConstructor
public class EventoPendenteController {

    private final EventoPendenteService service;
    private final RecepcaoEventoContabilService recepcaoService;

    @Operation(summary = "Listar pendências (paginado, filtro opcional por evento)")
    @GetMapping
    @PreAuthorize("hasAuthority('CONTABIL_CONSULTAR')")
    public PageResponse<EventoPendenteResponse> listar(
            @RequestParam Long empresaId,
            @RequestParam(required = false) EventoContabil evento,
            @PageableDefault(sort = "dataLancamento", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, evento, pageable));
    }

    @Operation(summary = "Reprocessar uma pendência com a regra atual")
    @PostMapping("/{id}/reprocessar")
    @PreAuthorize("hasAuthority('CONTABIL_LANCAR')")
    public LancamentoContabilResponse reprocessar(@PathVariable Long id) {
        return recepcaoService.contabilizar(service.eventoEmAberto(id)).lancamento();
    }

    @Operation(summary = "Reprocessar as pendências da empresa (até 500)")
    @PostMapping("/reprocessar")
    @PreAuthorize("hasAuthority('CONTABIL_LANCAR')")
    public ReprocessamentoResponse reprocessarTodas(@RequestParam Long empresaId) {
        return recepcaoService.reprocessarTodas(empresaId);
    }

    @Operation(summary = "Descartar uma pendência", description = "O evento não será mais contabilizado automaticamente")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('CONTABIL_LANCAR')")
    public void descartar(@PathVariable Long id) {
        service.descartar(id);
    }
}
