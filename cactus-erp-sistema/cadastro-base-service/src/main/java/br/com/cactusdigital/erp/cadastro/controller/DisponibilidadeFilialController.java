package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.dto.DisponibilidadeFilialDTO;
import br.com.cactusdigital.erp.cadastro.service.DisponibilidadeFilialService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Produto - disponibilidade por filial")
@RestController
@RequestMapping("/api/v1/produtos")
@RequiredArgsConstructor
public class DisponibilidadeFilialController {

    private final DisponibilidadeFilialService service;

    @Operation(summary = "Consultar se a filial vende o produto")
    @GetMapping("/{id}/disponibilidade")
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_CONSULTAR')")
    public DisponibilidadeFilialDTO consultar(@PathVariable Long id, @RequestParam Long empresaId) {
        return service.consultar(id, empresaId);
    }

    @Operation(summary = "Definir se a filial vende o produto")
    @PutMapping("/{id}/disponibilidade")
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_EDITAR')")
    public DisponibilidadeFilialDTO definir(@PathVariable Long id, @Valid @RequestBody DisponibilidadeFilialDTO pedido) {
        return service.definir(id, pedido);
    }

    @Operation(summary = "Produtos que a filial não vende, entre os ids informados (sincronização do PDV)")
    @GetMapping("/indisponiveis")
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_CONSULTAR')")
    public List<Long> indisponiveis(@RequestParam Long empresaId, @RequestParam List<Long> ids) {
        return service.indisponiveis(empresaId, ids);
    }
}
