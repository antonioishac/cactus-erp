package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.report.ColunaRelatorio;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import br.com.cactusdigital.erp.common.report.ReportEngine;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.common.report.ReportHttpSupport;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio;
import br.com.cactusdigital.erp.estoque.dto.CentralRelatorioRequest;
import br.com.cactusdigital.erp.estoque.service.CentralRelatorioService;
import br.com.cactusdigital.erp.estoque.service.CentralRelatorioService.Modelo;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Central de relatórios — Estoque")
@RestController
@RequestMapping("/api/v1/relatorios/central")
@PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
@RequiredArgsConstructor
public class CentralRelatorioController {

    private final CentralRelatorioService service;
    private final ReportEngine reportEngine;

    public record ModeloResponse(Modelo codigo, String grupo, String titulo, boolean usaPeriodo, boolean usaDataBase,
            List<ColunaRelatorio> colunas) {
    }

    public record PaginaResponse(List<ColunaRelatorio> colunas, List<ResultadoRelatorio.Linha> linhas,
            int totalLinhas, int totalRegistros) {
    }

    @GetMapping
    public List<ModeloResponse> modelos(Authentication autenticacao) {
        boolean custo = PermissaoCusto.podeVer(autenticacao);
        return Arrays.stream(Modelo.values())
                .map(m -> new ModeloResponse(m, m.grupo(), m.titulo(), m.usaPeriodo(), m.usaDataBase(),
                        m.colunas().stream().filter(c -> custo || !c.sigilosa()).toList()))
                .toList();
    }

    @PostMapping("/{modelo}")
    public PaginaResponse consultar(@PathVariable Modelo modelo, @RequestBody CentralRelatorioRequest pedido,
            @AuthenticationPrincipal Jwt jwt, Authentication autenticacao) {
        ResultadoRelatorio r = executar(modelo, pedido, jwt, autenticacao).resultado();
        int pagina = pedido.pagina() == null ? 0 : Math.max(pedido.pagina(), 0);
        int tamanho = pedido.tamanho() == null ? 100 : Math.clamp(pedido.tamanho(), 1, 500);
        return new PaginaResponse(r.colunas(), r.pagina(pagina, tamanho), r.linhas().size(), r.totalRegistros());
    }

    @PostMapping("/{modelo}/exportar")
    public ResponseEntity<byte[]> exportar(@PathVariable Modelo modelo, @RequestParam ReportFormat formato,
            @RequestBody CentralRelatorioRequest pedido, @AuthenticationPrincipal Jwt jwt,
            Authentication autenticacao) {
        CentralRelatorioService.Execucao e = executar(modelo, pedido, jwt, autenticacao);
        byte[] conteudo = reportEngine.gerarDinamico(modelo.titulo(), e.filtros(), e.resultado(), formato);
        return ReportHttpSupport.download(conteudo, formato, modelo.name().toLowerCase(Locale.ROOT).replace('_', '-'));
    }

    private CentralRelatorioService.Execucao executar(Modelo modelo, CentralRelatorioRequest pedido, Jwt jwt,
            Authentication autenticacao) {
        Number empresaId = jwt.getClaim("empresaId");
        return service.executar(modelo, pedido, empresaId == null ? null : empresaId.longValue(),
                PermissaoCusto.podeVer(autenticacao));
    }
}
