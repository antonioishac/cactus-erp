package br.com.cactusdigital.erp.bi.controller;

import br.com.cactusdigital.erp.bi.dto.CanalVenda;
import br.com.cactusdigital.erp.bi.dto.MaisVendidoItemResponse;
import br.com.cactusdigital.erp.bi.dto.MaisVendidosResponse;
import br.com.cactusdigital.erp.bi.dto.OrdemMaisVendidos;
import br.com.cactusdigital.erp.bi.dto.PeriodoMaisVendidos;
import br.com.cactusdigital.erp.bi.service.MaisVendidosService;
import br.com.cactusdigital.erp.bi.service.RelatorioBiNomesService;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.common.report.ReportHttpSupport;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Mais vendidos", description = "Produtos mais vendidos e em alta/queda, por filial, canal, hora e dia da semana")
@RestController
@RequestMapping("/api/v1/indicadores/mais-vendidos")
@RequiredArgsConstructor
public class MaisVendidosController {

    /** Quem pode ver custo (e portanto margem). */
    private static final String PERMISSAO_CUSTO = "PRODUCAO_CONSULTAR";

    private final MaisVendidosService service;
    private final RelatorioBiNomesService nomesService;
    private final ReportEngine reportEngine;

    @Operation(summary = "Ranking de produtos vendidos", description = "Período corrente comparado com o mesmo trecho do anterior. "
            + "Margem só com " + PERMISSAO_CUSTO + " (custo médio atual)")
    @GetMapping
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public MaisVendidosResponse consultar(
            @RequestParam(defaultValue = "HOJE") PeriodoMaisVendidos periodo, @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) CanalVenda canal, @RequestParam(defaultValue = "FATURAMENTO") OrdemMaisVendidos ordem,
            Pageable pageable, Authentication autenticacao) {
        boolean comMargem = podeVerCusto(autenticacao);
        var resultado = service.ranking(periodo, empresaId, canal, ordem, comMargem);
        var faixas = service.faixas(resultado.atual(), empresaId, canal);
        List<MaisVendidoItemResponse> todos = resultado.itens();
        int de = (int) Math.min(pageable.getOffset(), todos.size());
        int ate = Math.min(de + pageable.getPageSize(), todos.size());
        return new MaisVendidosResponse(resultado.atual().inicio(), resultado.atual().fim(), resultado.anterior().inicio(),
                resultado.anterior().fim(), resultado.valorTotal(), resultado.valorTotalAnterior(), comMargem,
                PageResponse.of(new PageImpl<>(todos.subList(de, ate), pageable, todos.size())),
                faixas.porHora(), faixas.porDiaSemana());
    }

    @Operation(summary = "Exportar mais vendidos em PDF")
    @GetMapping(value = "/pdf", produces = "application/pdf")
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public ResponseEntity<byte[]> pdf(
            @RequestParam(defaultValue = "HOJE") PeriodoMaisVendidos periodo, @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) CanalVenda canal, @RequestParam(defaultValue = "FATURAMENTO") OrdemMaisVendidos ordem,
            Authentication autenticacao) {
        return exportar(periodo, empresaId, canal, ordem, autenticacao, ReportFormat.PDF);
    }

    @Operation(summary = "Exportar mais vendidos em Excel")
    @GetMapping(value = "/xlsx", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @PreAuthorize("hasAuthority('BI_CONSULTAR')")
    public ResponseEntity<byte[]> xlsx(
            @RequestParam(defaultValue = "HOJE") PeriodoMaisVendidos periodo, @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) CanalVenda canal, @RequestParam(defaultValue = "FATURAMENTO") OrdemMaisVendidos ordem,
            Authentication autenticacao) {
        return exportar(periodo, empresaId, canal, ordem, autenticacao, ReportFormat.XLSX);
    }

    private ResponseEntity<byte[]> exportar(PeriodoMaisVendidos periodo, Long empresaId, CanalVenda canal, OrdemMaisVendidos ordem,
                                            Authentication autenticacao, ReportFormat formato) {
        var resultado = service.ranking(periodo, empresaId, canal, ordem, podeVerCusto(autenticacao));
        DateTimeFormatter data = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        Map<String, Object> parametros = new HashMap<>();
        parametros.put("P_FILTROS", "Período: " + resultado.atual().inicio().format(data) + " a "
                + resultado.atual().fim().format(data) + "   |   Empresa: " + nomesService.nomeEmpresa(empresaId)
                + "   |   Canal: " + (canal != null ? canal : "Todos") + "   |   Ordem: " + ordem);
        parametros.put("P_DATA_GERACAO", LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        byte[] conteudo = reportEngine.gerar(getClass().getClassLoader(), "reports/mais-vendidos.jrxml", resultado.itens(),
                parametros, formato);
        return ReportHttpSupport.download(conteudo, formato, "mais-vendidos");
    }

    private static boolean podeVerCusto(Authentication autenticacao) {
        return autenticacao.getAuthorities().stream().anyMatch(a -> PERMISSAO_CUSTO.equals(a.getAuthority()));
    }
}
