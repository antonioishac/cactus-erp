package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.AtualizacaoLoteRequest;
import br.com.cactusdigital.erp.loja.dto.AtualizacaoLoteResponse;
import br.com.cactusdigital.erp.loja.dto.PainelLojaResponse;
import br.com.cactusdigital.erp.loja.dto.PersonalizacaoRequest;
import br.com.cactusdigital.erp.loja.dto.PersonalizacaoResponse;
import br.com.cactusdigital.erp.loja.dto.QuadroPedidosResponse;
import br.com.cactusdigital.erp.loja.service.PainelLojaService;
import br.com.cactusdigital.erp.loja.service.PersonalizacaoLojaService;
import br.com.cactusdigital.erp.loja.service.ProdutoLojaLoteService;
import br.com.cactusdigital.erp.loja.service.QuadroPedidosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Telas de apoio do painel do lojista: pendências, kanban de pedidos, edição em lote e marca. */
@Tag(name = "Painel do lojista")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PainelLojistaController {

    private final PainelLojaService painel;
    private final QuadroPedidosService quadro;
    private final ProdutoLojaLoteService lote;
    private final PersonalizacaoLojaService personalizacao;

    @Operation(summary = "Pendências e comparativo com o período anterior")
    @GetMapping("/lojas/{lojaId}/painel")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PainelLojaResponse painel(@PathVariable Long lojaId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return painel.calcular(lojaId, de, ate);
    }

    @Operation(summary = "Pedidos por situação (kanban)", description = "Os 30 mais recentes de cada coluna + total real")
    @GetMapping("/pedidos/quadro")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public QuadroPedidosResponse quadro(@RequestParam(required = false) Long lojaId) {
        return quadro.montar(lojaId);
    }

    @Operation(summary = "Editar produtos em lote", description = "Situação, categoria e/ou reajuste percentual de preço; tudo ou nada")
    @PatchMapping("/produtos-loja/lote")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public AtualizacaoLoteResponse lote(@Valid @RequestBody AtualizacaoLoteRequest request) {
        return lote.aplicar(request);
    }

    @Operation(summary = "Marca da loja (painel)")
    @GetMapping("/lojas/{lojaId}/personalizacao")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PersonalizacaoResponse marca(@PathVariable Long lojaId) {
        return personalizacao.buscar(lojaId);
    }

    @Operation(summary = "Salvar a marca da loja", description = "Cores, slogan, aviso do topo, redes sociais e rodapé; campo vazio limpa")
    @PutMapping("/lojas/{lojaId}/personalizacao")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PersonalizacaoResponse salvarMarca(@PathVariable Long lojaId, @Valid @RequestBody PersonalizacaoRequest request) {
        return personalizacao.salvar(lojaId, request);
    }
}
