package br.com.cactusdigital.erp.fiscal.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.fiscal.dto.CancelarNotaFiscalRequest;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.service.NotaFiscalEletronicaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Nota Fiscal Eletrônica", description = "RASCUNHO (composta a partir da Venda) → (emitir) → AUTORIZADA/DENEGADA/REJEITADA/ERRO, transmitida direto à SEFAZ")
@RestController
@RequestMapping("/api/v1/notas-fiscais")
@RequiredArgsConstructor
public class NotaFiscalEletronicaController {

    private final NotaFiscalEletronicaService service;
    private final br.com.cactusdigital.erp.fiscal.service.IntegracaoNfeVendaService integracaoService;
    private final br.com.cactusdigital.erp.fiscal.service.NotaFiscalPedidoService pedidoService;
    private final br.com.cactusdigital.erp.fiscal.service.DevolucaoNfeService devolucaoService;
    private final br.com.cactusdigital.erp.fiscal.service.DanfeNfeService danfeService;

    @Operation(summary = "Listar notas fiscais eletrônicas", description = "Opcionalmente por situação e empresa")
    @ApiResponse(responseCode = "200", description = "Página de notas fiscais")
    @GetMapping
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public PageResponse<NotaFiscalEletronicaResponse> listar(
            @org.springframework.web.bind.annotation.RequestParam(required = false)
            br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal situacao,
            @org.springframework.web.bind.annotation.RequestParam(required = false) Long empresaId,
            Pageable pageable) {
        return PageResponse.of(service.listar(situacao, empresaId, pageable));
    }

    @Operation(summary = "Buscar nota fiscal por id", description = "Inclui os itens")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Nota fiscal encontrada"),
            @ApiResponse(responseCode = "404", description = "Nota fiscal não encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public NotaFiscalEletronicaResponse buscarPorId(@PathVariable Long id) {
        return service.buscarPorId(id);
    }

    @Operation(summary = "A venda tem devolução por NF-e?", description = "Autorizada, ou em ERRO (a SEFAZ pode ter autorizado). Usado pelo vendas-service para barrar o cancelamento")
    @GetMapping("/de-venda/{vendaId}/tem-devolucao")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public boolean temDevolucao(@PathVariable Long vendaId) {
        return service.temDevolucao(vendaId);
    }

    @Operation(summary = "Gerar nota fiscal a partir de uma venda",
            description = "A venda precisa estar CONFIRMADA (vendas-service). Compõe o RASCUNHO com itens/tributação já resolvida — não emite ainda, ver POST /notas-fiscais/{id}/emitir")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Nota fiscal composta em RASCUNHO"),
            @ApiResponse(responseCode = "404", description = "Venda, cliente, produto ou empresa não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Esta venda já tem nota fiscal gerada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Venda não está CONFIRMADA, ou empresa sem configuração fiscal completa", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "Falha ao consultar vendas-service ou cadastro-base-service", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/de-venda/{vendaId}")
    @PreAuthorize("hasAuthority('FISCAL_EMITIR')")
    public ResponseEntity<NotaFiscalEletronicaResponse> gerarDeVenda(@PathVariable Long vendaId) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(service.gerarDeVenda(vendaId));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Corrida: outra requisição inseriu a nota ativa da venda entre a checagem e o INSERT.
            // Repete uma vez; a checagem existsBy agora enxerga a nota e devolve o 409 de negócio.
            return ResponseEntity.status(HttpStatus.CREATED).body(service.gerarDeVenda(vendaId));
        }
    }

    @Operation(summary = "Informar data de saída e volumes/peso", description = "Só RASCUNHO ou REJEITADA; vai no XML (dhSaiEnt, transp/vol) e no DANFE")
    @org.springframework.web.bind.annotation.PutMapping("/{id}/transporte")
    @PreAuthorize("hasAuthority('FISCAL_EMITIR')")
    public NotaFiscalEletronicaResponse informarTransporte(@PathVariable Long id,
            @Valid @RequestBody br.com.cactusdigital.erp.fiscal.dto.DadosTransporteNfeRequest request) {
        return service.informarTransporte(id, request);
    }

    @Operation(summary = "Emitir a nota fiscal na SEFAZ",
            description = "Monta o XML (NF-e 4.00, modelo 55), assina com o certificado A1 da empresa, valida no XSD e transmite em modo síncrono. "
                    + "Retorno fiscal vira AUTORIZADA/DENEGADA/REJEITADA (cStat e motivo gravados); falha de comunicação vira ERRO, com a chave gravada, e pode ser reenviada. "
                    + "Aceita RASCUNHO, REJEITADA (reenvio com o mesmo número após corrigir o cadastro) e ERRO.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Retorno da SEFAZ processado (AUTORIZADA/DENEGADA/REJEITADA/ERRO)"),
            @ApiResponse(responseCode = "404", description = "Nota fiscal não encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Nota fiscal não está RASCUNHO/REJEITADA/ERRO", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Documento inválido no leiaute, tributação não suportada, certificado/cadeia não configurados ou produção desabilitada — nada foi enviado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{id}/emitir")
    @PreAuthorize("hasAuthority('FISCAL_EMITIR')")
    public NotaFiscalEletronicaResponse emitir(@PathVariable Long id) {
        service.emitir(id);
        return integracaoService.integrar(id); // depois do commit da autorização: falha aqui não a desfaz
    }

    @Operation(summary = "Cancelar a NF-e na SEFAZ (evento 110111)",
            description = "Só NF-e AUTORIZADA. O prazo é da SEFAZ (24h na regra geral). Rejeição ou falha de comunicação não alteram a nota")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cancelamento homologado — nota CANCELADA"),
            @ApiResponse(responseCode = "404", description = "Nota fiscal não encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Nota não está AUTORIZADA", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "SEFAZ rejeitou o cancelamento (ex.: 501 prazo), ou certificado/ambiente não configurado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "Falha de comunicação com a SEFAZ", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public NotaFiscalEletronicaResponse cancelar(@PathVariable Long id, @Valid @RequestBody CancelarNotaFiscalRequest request) {
        service.cancelar(id, request);
        return integracaoService.integrar(id);
    }

    @Operation(summary = "Reprocessar venda/estoque/financeiro da NF-e", description = "Aviso de cancelamento à venda, devolução autorizada ou ICMS-ST pendentes (ver integracaoErro). Idempotente")
    @PostMapping("/{id}/integracao")
    @PreAuthorize("hasAuthority('FISCAL_EMITIR')")
    public NotaFiscalEletronicaResponse integrar(@PathVariable Long id) {
        return integracaoService.integrar(id);
    }

    @Operation(summary = "Baixar o XML processado (nfeProc)", description = "NF-e assinada + protocolo da SEFAZ. Só para notas AUTORIZADA/DENEGADA")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "XML da nota", content = @Content(mediaType = MediaType.APPLICATION_XML_VALUE)),
            @ApiResponse(responseCode = "404", description = "Nota não encontrada ou sem XML processado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(value = "/{id}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public ResponseEntity<String> baixarXml(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"nfe-" + id + ".xml\"")
                .body(service.buscarXmlProcessado(id));
    }

    @Operation(summary = "Baixar o DANFE (PDF)", description = "DANFE com canhoto, chave formatada, código de barras Code 128C, quadro de impostos e transportador. Só NF-e AUTORIZADA ou CANCELADA")
    @GetMapping(value = "/{id}/danfe", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public ResponseEntity<byte[]> baixarDanfe(@PathVariable Long id) {
        return br.com.cactusdigital.erp.common.report.ReportHttpSupport.download(danfeService.gerar(id),
                br.com.cactusdigital.erp.common.report.ReportFormat.PDF, "danfe-nfe-" + id);
    }

    @Operation(summary = "Gerar NF-e de devolução (finNFe=4)", description = "Compõe um RASCUNHO de entrada referenciando a NF-e AUTORIZADA; sem corpo devolve todo o saldo. Depois transmita com /emitir")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Rascunho da devolução criado"),
            @ApiResponse(responseCode = "409", description = "NF-e de origem não está AUTORIZADA", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Destinatário contribuinte, quantidade acima do saldo ou CFOP sem devolução", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{id}/devolucao")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FISCAL_EMITIR')")
    public NotaFiscalEletronicaResponse devolver(@PathVariable Long id,
            @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody(required = false)
            br.com.cactusdigital.erp.fiscal.dto.DevolverNotaFiscalRequest request) {
        return devolucaoService.devolver(id, request);
    }

    @Operation(summary = "Gerar NF-e 55 de pedido da loja (venda interestadual)", description = "Desligado por padrão (cactus.fiscal.loja.nfe-interestadual)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Rascunho criado"),
            @ApiResponse(responseCode = "409", description = "Pedido já tem documento fiscal", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Recurso desligado, entrega na mesma UF ou dado faltante", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/de-pedido/{pedidoId}")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FISCAL_EMITIR')")
    public NotaFiscalEletronicaResponse gerarDePedido(@PathVariable Long pedidoId,
            @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody
            br.com.cactusdigital.erp.fiscal.dto.GerarNfeDePedidoRequest request) {
        return pedidoService.gerarDePedido(pedidoId, request.codigoIbgeMunicipio());
    }
}
