package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.estoque.dto.EstoqueNegativoResponse;
import br.com.cactusdigital.erp.estoque.dto.EstoqueParadoResponse;
import br.com.cactusdigital.erp.estoque.dto.SugestaoReposicaoResponse;
import br.com.cactusdigital.erp.estoque.service.InsightsEstoqueService;
import br.com.cactusdigital.erp.estoque.service.RelatorioEstoqueNomesService;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.Authentication;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Insights de estoque", description = "Sugestão de reposição e estoque parado, calculados sob demanda do ledger")
@RestController
@RequestMapping("/api/v1/insights")
@RequiredArgsConstructor
public class InsightsEstoqueController {

    private final InsightsEstoqueService service;
    private final RelatorioEstoqueNomesService nomesService;

    @Operation(summary = "Sugerir reposição", description = "Produtos que acabam antes do prazo de reposição, o mais urgente primeiro")
    @GetMapping("/reposicao")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<SugestaoReposicaoResponse> reposicao(
            @RequestParam Long empresaId,
            @RequestParam(defaultValue = "60") @Min(7) @Max(365) int diasHistorico,
            @RequestParam(defaultValue = "7") @Min(0) @Max(180) int prazoDias,
            @RequestParam(defaultValue = "30") @Min(1) @Max(180) int coberturaDias,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limite) {
        return nomesService.reposicao(service.reposicao(empresaId, diasHistorico, prazoDias, coberturaDias).stream()
                .limit(limite).toList());
    }

    @Operation(summary = "Previsão de ruptura", description = "Em quantos dias o disponível acaba, pela média por dia da semana")
    @GetMapping("/ruptura")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<br.com.cactusdigital.erp.estoque.dto.PrevisaoRupturaResponse> ruptura(
            @RequestParam Long empresaId,
            @RequestParam(defaultValue = "90") @Min(14) @Max(365) int diasHistorico) {
        return service.ruptura(empresaId, diasHistorico);
    }

    @Operation(summary = "Previsão de ruptura com pedidos em aberto",
            description = "Mesma previsão, somando ao disponível o que está a caminho na data prevista")
    @PostMapping("/ruptura")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<br.com.cactusdigital.erp.estoque.dto.PrevisaoRupturaResponse> rupturaComPedidos(
            @Valid @RequestBody br.com.cactusdigital.erp.estoque.dto.RupturaRequest request) {
        return service.ruptura(request.empresaId(),
                request.diasHistorico() == null ? 90 : request.diasHistorico(), request.aCaminho());
    }

    @Operation(summary = "Estoque parado", description = "Produtos com saldo e sem saída no período, o maior valor imobilizado primeiro")
    @GetMapping("/estoque-parado")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<EstoqueParadoResponse> parados(
            @RequestParam Long empresaId,
            @RequestParam(defaultValue = "60") @Min(7) @Max(730) int dias,
            @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limite,
            Authentication autenticacao) {
        boolean custo = PermissaoCusto.podeVer(autenticacao);
        return nomesService.parados(service.parados(empresaId, dias).stream().limit(limite)
                .map(p -> custo ? p : new EstoqueParadoResponse(p.produtoId(), p.produtoNome(), p.quantidade(), null,
                        p.ultimaSaida(), p.sugestao(), p.motivo()))
                .toList());
    }

    @Operation(summary = "Perdas suspeitas",
            description = "Faltas recorrentes (perdas e ajustes para menos) por produto, turno do registro e depósito")
    @GetMapping("/perdas-suspeitas")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<br.com.cactusdigital.erp.estoque.dto.PerdaSuspeitaResponse> perdasSuspeitas(
            @RequestParam Long empresaId,
            @RequestParam(defaultValue = "180") @Min(30) @Max(730) int dias,
            @RequestParam(defaultValue = "3") @Min(2) @Max(50) int minimo,
            Authentication autenticacao) {
        boolean custo = PermissaoCusto.podeVer(autenticacao);
        return nomesService.perdas(service.perdasSuspeitas(empresaId, dias, minimo).stream()
                .map(p -> custo ? p : p.semValor()).toList());
    }

    @Operation(summary = "Estoque negativo", description = "Saldos abaixo de zero por depósito, o mais negativo primeiro")
    @GetMapping("/estoque-negativo")
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public List<EstoqueNegativoResponse> negativos(@RequestParam Long empresaId) {
        return nomesService.negativos(service.negativos(empresaId));
    }
}
