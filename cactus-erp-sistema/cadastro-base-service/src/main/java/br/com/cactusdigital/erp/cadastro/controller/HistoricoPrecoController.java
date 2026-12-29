package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.dto.PrecoHistoricoResponse;
import br.com.cactusdigital.erp.cadastro.service.HistoricoPrecoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Histórico de preços", description = "Alterações do preço de venda e do custo do produto")
@RestController
@RequestMapping("/api/v1/produtos/{id}/historico-precos")
@RequiredArgsConstructor
public class HistoricoPrecoController {

    private final HistoricoPrecoService service;

    @Operation(summary = "Últimas 100 alterações de preço de venda e custo (custo só com CUSTO_CONSULTAR)")
    @GetMapping
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_EDITAR')")
    public List<PrecoHistoricoResponse> listar(@PathVariable Long id) {
        return service.listar(id);
    }
}
