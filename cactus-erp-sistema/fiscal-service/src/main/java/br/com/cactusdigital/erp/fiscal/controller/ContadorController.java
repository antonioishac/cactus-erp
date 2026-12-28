package br.com.cactusdigital.erp.fiscal.controller;

import br.com.cactusdigital.erp.fiscal.dto.NumeracaoSerieResponse;
import br.com.cactusdigital.erp.fiscal.service.NumeracaoFiscalService;
import br.com.cactusdigital.erp.fiscal.service.PacoteContadorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Contador", description = "Entrega de documentos fiscais à contabilidade")
@RestController
@RequestMapping("/api/v1/contador")
@RequiredArgsConstructor
public class ContadorController {

    private final PacoteContadorService pacoteService;
    private final NumeracaoFiscalService numeracaoService;
    private final br.com.cactusdigital.erp.fiscal.service.ResumoCfopService resumoService;
    private final br.com.cactusdigital.erp.common.report.ReportEngine reportEngine;

    @Operation(summary = "NF-e/NFC-e autorizadas do período por CFOP e CST")
    @GetMapping("/resumo-cfop")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public List<br.com.cactusdigital.erp.fiscal.dto.ResumoCfopItem> resumo(@RequestParam Long empresaId,
            @RequestParam LocalDate dataInicio, @RequestParam LocalDate dataFim) {
        return resumoService.resumir(empresaId, dataInicio, dataFim);
    }

    @Operation(summary = "Resumo por CFOP/CST em PDF ou XLSX")
    @GetMapping("/resumo-cfop/{formato:pdf|xlsx}")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public ResponseEntity<byte[]> resumoArquivo(@PathVariable String formato, @RequestParam Long empresaId,
            @RequestParam LocalDate dataInicio, @RequestParam LocalDate dataFim) {
        var saida = br.com.cactusdigital.erp.common.report.ReportFormat.valueOf(formato.toUpperCase(java.util.Locale.ROOT));
        var resultado = resumoService.paraRelatorio(resumoService.resumir(empresaId, dataInicio, dataFim));
        var data = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        String filtro = "Empresa #" + empresaId + " — " + dataInicio.format(data) + " a " + dataFim.format(data);
        return br.com.cactusdigital.erp.common.report.ReportHttpSupport.download(
                reportEngine.gerarDinamico("Resumo por CFOP/CST", filtro, resultado, saida), saida, "resumo-cfop");
    }
    private final br.com.cactusdigital.erp.fiscal.service.ValidadeCertificadoService certificadoService;

    @Operation(summary = "Validade do certificado A1 da empresa (A3 não é aberto)")
    @GetMapping("/certificado")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public br.com.cactusdigital.erp.fiscal.dto.ValidadeCertificadoResponse certificado(@RequestParam Long empresaId) {
        return certificadoService.consultar(empresaId);
    }

    @Operation(summary = "Números de NF-e/NFC-e pulados ou parados, por série")
    @GetMapping("/numeracao")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public List<NumeracaoSerieResponse> numeracao(@RequestParam Long empresaId) {
        return numeracaoService.conferir(empresaId);
    }

    @Operation(summary = "ZIP com XML, DANFE e índice das notas do período")
    @GetMapping(value = "/pacote", produces = "application/zip")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public ResponseEntity<byte[]> pacote(@RequestParam Long empresaId, @RequestParam LocalDate dataInicio,
            @RequestParam LocalDate dataFim, @RequestParam(defaultValue = "false") boolean danfe) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"contador-" + empresaId + "-" + dataInicio + "-a-" + dataFim + ".zip\"")
                .body(pacoteService.gerar(empresaId, dataInicio, dataFim, danfe));
    }
}
