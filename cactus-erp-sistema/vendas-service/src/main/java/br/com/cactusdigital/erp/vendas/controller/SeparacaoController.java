package br.com.cactusdigital.erp.vendas.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.vendas.dto.ConferenciaRequest;
import br.com.cactusdigital.erp.vendas.dto.SeparacaoResponse;
import br.com.cactusdigital.erp.vendas.service.SeparacaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Separação", description = "Separação e conferência de vendas confirmadas com leitor")
@RestController
@RequestMapping("/api/v1/vendas")
@RequiredArgsConstructor
public class SeparacaoController {

    private final SeparacaoService service;

    @Operation(summary = "Vendas confirmadas aguardando conferência")
    @GetMapping("/separacao")
    @PreAuthorize("hasAuthority('VENDAS_CONSULTAR')")
    public PageResponse<SeparacaoResponse> pendentes(@PageableDefault(sort = "id") Pageable pageable) {
        return PageResponse.of(service.pendentes(pageable));
    }

    @Operation(summary = "Gravar quantidades conferidas e, opcionalmente, concluir")
    @PutMapping("/{id}/conferencia")
    @PreAuthorize("hasAuthority('VENDAS_VENDER')")
    public SeparacaoResponse conferir(@PathVariable Long id, @Valid @RequestBody ConferenciaRequest request) {
        return service.conferir(id, request);
    }
}
