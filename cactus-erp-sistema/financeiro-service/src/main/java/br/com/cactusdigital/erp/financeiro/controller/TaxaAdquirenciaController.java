package br.com.cactusdigital.erp.financeiro.controller;

import br.com.cactusdigital.erp.financeiro.dto.TaxaAdquirenciaRequest;
import br.com.cactusdigital.erp.financeiro.dto.TaxaAdquirenciaResponse;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.service.TaxaAdquirenciaService;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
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

@Tag(name = "Taxas de adquirência", description = "Taxa (MDR) e prazo de repasse por empresa × bandeira × modalidade; bandeira em branco = padrão (TODAS)")
@RestController
@RequestMapping("/api/v1/taxas-adquirencia")
@RequiredArgsConstructor
public class TaxaAdquirenciaController {

    private final TaxaAdquirenciaService service;

    @Operation(summary = "Listar taxas de adquirência")
    @ApiResponse(responseCode = "200", description = "Página de taxas")
    @GetMapping
    @PreAuthorize("hasAuthority('FINANCEIRO_CONSULTAR')")
    public PageResponse<TaxaAdquirenciaResponse> listar(
            @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) String bandeira,
            @RequestParam(required = false) ModalidadeRecebivel modalidade,
            @RequestParam(required = false) Boolean ativo,
            @PageableDefault(size = 20, sort = "bandeira") Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, bandeira, modalidade, ativo, pageable));
    }

    @Operation(summary = "Buscar taxa por id")
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANCEIRO_CONSULTAR')")
    public TaxaAdquirenciaResponse buscarPorId(@PathVariable Long id) {
        return service.buscarPorId(id);
    }

    @Operation(summary = "Cadastrar taxa de adquirência", description = "409 se já existe taxa para empresa + bandeira + modalidade")
    @PostMapping
    @PreAuthorize("hasAuthority('FINANCEIRO_GERENCIAR')")
    public ResponseEntity<TaxaAdquirenciaResponse> criar(@Valid @RequestBody TaxaAdquirenciaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Atualizar taxa de adquirência", description = "Só vale para recebíveis gerados dali em diante; os já gerados mantêm a taxa da época")
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANCEIRO_GERENCIAR')")
    public TaxaAdquirenciaResponse atualizar(@PathVariable Long id, @Valid @RequestBody TaxaAdquirenciaRequest request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Inativar taxa de adquirência")
    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANCEIRO_GERENCIAR')")
    public ResponseEntity<Void> inativar(@PathVariable Long id) {
        service.inativar(id);
        return ResponseEntity.noContent().build();
    }
}
