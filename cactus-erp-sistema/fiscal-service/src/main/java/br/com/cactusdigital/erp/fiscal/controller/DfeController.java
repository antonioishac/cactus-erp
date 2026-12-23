package br.com.cactusdigital.erp.fiscal.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.fiscal.dto.AgendamentoDfeRequest;
import br.com.cactusdigital.erp.fiscal.dto.ConsultaDfeResponse;
import br.com.cactusdigital.erp.fiscal.dto.ConsultarDfePorChaveRequest;
import br.com.cactusdigital.erp.fiscal.dto.ConsultarDfePorNsuRequest;
import br.com.cactusdigital.erp.fiscal.dto.ConsultarDfeRequest;
import br.com.cactusdigital.erp.fiscal.dto.DfeControleResponse;
import br.com.cactusdigital.erp.fiscal.dto.DfeDocumentoResponse;
import br.com.cactusdigital.erp.fiscal.dto.DfeManifestacaoResponse;
import br.com.cactusdigital.erp.fiscal.dto.ManifestarDfeRequest;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import br.com.cactusdigital.erp.fiscal.service.DfeDocumentoService;
import br.com.cactusdigital.erp.fiscal.service.DistribuicaoDfeService;
import br.com.cactusdigital.erp.fiscal.service.ManifestacaoDestinatarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "DF-e (distribuição e manifestação)", description = "NF-e recebidas pelo Ambiente Nacional e manifestação do destinatário. "
        + "Certificado A3: somente homologação (produção responde 422 FISCAL_CERTIFICADO_SOMENTE_HOMOLOGACAO)")
@RestController
@RequestMapping("/api/v1/dfe")
@RequiredArgsConstructor
public class DfeController {

    private final DistribuicaoDfeService distribuicaoService;
    private final DfeDocumentoService documentoService;
    private final ManifestacaoDestinatarioService manifestacaoService;

    @Operation(summary = "Listar NF-e recebidas", description = "Filtros: empresa, situação da manifestação e busca por chave/CNPJ/nome do emitente")
    @GetMapping("/documentos")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public PageResponse<DfeDocumentoResponse> listar(@RequestParam(required = false) Long empresaId,
                                                     @RequestParam(required = false) SituacaoManifestacaoDfe situacaoManifestacao,
                                                     @RequestParam(required = false) String busca, Pageable pageable) {
        return PageResponse.of(documentoService.listar(empresaId, situacaoManifestacao, busca, pageable));
    }

    @Operation(summary = "Buscar NF-e recebida por id")
    @ApiResponse(responseCode = "404", description = "Documento não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    @GetMapping("/documentos/{id}")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public DfeDocumentoResponse buscar(@PathVariable Long id) {
        return documentoService.buscarPorId(id);
    }

    @Operation(summary = "Baixar o XML recebido (resNFe ou procNFe)")
    @GetMapping(value = "/documentos/{id}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public ResponseEntity<String> baixarXml(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"dfe-" + id + ".xml\"")
                .body(documentoService.buscarXml(id));
    }

    @Operation(summary = "Situação do controle de NSU da empresa", description = "Último NSU, último cStat e a partir de quando a próxima consulta é permitida")
    @GetMapping("/controle")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public DfeControleResponse controle(@RequestParam Long empresaId) {
        return distribuicaoService.buscarControle(empresaId);
    }

    @Operation(summary = "Consultar documentos novos (distNSU)", description = "A partir do último NSU guardado. Se a SEFAZ respondeu 137/656 há menos de 1 hora, "
            + "responde 429 sem consultar. Produção com certificado A3 → 422")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Consulta feita (ver codigoStatus: 138 com documentos, 137 sem, 656 consumo indevido)"),
            @ApiResponse(responseCode = "422", description = "Certificado A3 em produção / ambiente não permitido", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "429", description = "Dentro do intervalo mínimo de consulta", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "Falha de comunicação com a SEFAZ", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/consultas")
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public ConsultaDfeResponse consultar(@Valid @RequestBody ConsultarDfeRequest request) {
        return distribuicaoService.consultarNovos(request.empresaId());
    }

    @Operation(summary = "Consultar um NSU específico (consNSU)")
    @PostMapping("/consultas/nsu")
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public ConsultaDfeResponse consultarNsu(@Valid @RequestBody ConsultarDfePorNsuRequest request) {
        return distribuicaoService.consultarNsu(request.empresaId(), request.nsu());
    }

    @Operation(summary = "Consultar uma NF-e pela chave de acesso (consChNFe)")
    @PostMapping("/consultas/chave")
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public ConsultaDfeResponse consultarChave(@Valid @RequestBody ConsultarDfePorChaveRequest request) {
        return distribuicaoService.consultarChave(request.empresaId(), request.chaveAcesso());
    }

    @Operation(summary = "Incluir/retirar a empresa do job agendado", description = "O job em si continua desligado por padrão (cactus.fiscal.dfe.agendamento.habilitado)")
    @PutMapping("/controle/agendamento")
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public DfeControleResponse agendamento(@Valid @RequestBody AgendamentoDfeRequest request) {
        return distribuicaoService.definirAgendamento(request.empresaId(), request.ativo());
    }

    @Operation(summary = "Manifestar o destinatário sobre a NF-e", description = "CIENCIA (210210), CONFIRMACAO (210200), DESCONHECIMENTO (210220), NAO_REALIZADA (210240, exige justificativa de 15 a 255 caracteres). "
            + "Idempotente por chave+tipo: repetir devolve o registro existente (200) sem enviar à SEFAZ")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Evento processado pela SEFAZ (REGISTRADA ou REJEITADA)"),
            @ApiResponse(responseCode = "200", description = "Manifestação já registrada antes — nada enviado"),
            @ApiResponse(responseCode = "409", description = "Já existe manifestação conclusiva diferente", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Justificativa ausente/curta ou certificado A3 em produção", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/documentos/{id}/manifestacoes")
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public ResponseEntity<DfeManifestacaoResponse> manifestar(@PathVariable Long id, @Valid @RequestBody ManifestarDfeRequest request) {
        var resultado = manifestacaoService.manifestar(id, request);
        return ResponseEntity.status(resultado.criada() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.manifestacao());
    }

    @Operation(summary = "Histórico de manifestações da NF-e (registradas e rejeitadas)")
    @GetMapping("/documentos/{id}/manifestacoes")
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public List<DfeManifestacaoResponse> manifestacoes(@PathVariable Long id) {
        return manifestacaoService.listar(id);
    }
}
