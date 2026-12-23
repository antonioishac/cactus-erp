package br.com.cactusdigital.erp.fiscal.controller;

import br.com.cactusdigital.erp.fiscal.dto.OrientacaoSefaz;
import br.com.cactusdigital.erp.fiscal.service.CatalogoRejeicoesSefaz;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Catálogo de rejeições SEFAZ", description = "Orientação amigável por cStat (somente leitura)")
@RestController
@RequestMapping("/api/v1/catalogo-rejeicoes-sefaz")
public class CatalogoRejeicoesSefazController {

    @Operation(summary = "Listar o catálogo de cStat", description = "Filtro opcional por categoria: SUCESSO, CORRIGIR_DADOS, AGUARDAR, CONTINGENCIA, DEFINITIVA")
    @GetMapping
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public List<OrientacaoSefaz> listar(@RequestParam(required = false) String categoria) {
        return CatalogoRejeicoesSefaz.todos().stream()
                .filter(o -> categoria == null || categoria.isBlank() || o.categoria().equalsIgnoreCase(categoria))
                .toList();
    }

    @Operation(summary = "Orientação para um cStat", description = "Código fora do catálogo devolve orientação genérica pela faixa, sem descrição oficial")
    @GetMapping("/{codigo}")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public OrientacaoSefaz buscar(@PathVariable String codigo) {
        return CatalogoRejeicoesSefaz.orientar(codigo);
    }
}
