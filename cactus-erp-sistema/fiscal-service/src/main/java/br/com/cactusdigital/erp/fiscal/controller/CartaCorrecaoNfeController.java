package br.com.cactusdigital.erp.fiscal.controller;

import br.com.cactusdigital.erp.fiscal.dto.CartaCorrecaoRequest;
import br.com.cactusdigital.erp.fiscal.dto.CartaCorrecaoResponse;
import br.com.cactusdigital.erp.fiscal.service.CartaCorrecaoNfeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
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

@Tag(name = "Carta de Correção NF-e", description = "Evento 110110 da NF-e autorizada, transmitido direto à SEFAZ")
@RestController
@RequestMapping("/api/v1/notas-fiscais/{notaId}/cartas-correcao")
@RequiredArgsConstructor
public class CartaCorrecaoNfeController {

    private final CartaCorrecaoNfeService service;

    @Operation(summary = "Listar as cartas de correção da nota", description = "Homologadas e rejeitadas, da mais recente para a mais antiga")
    @GetMapping
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public List<CartaCorrecaoResponse> listar(@PathVariable Long notaId) {
        return service.listar(notaId);
    }

    @Operation(summary = "Enviar carta de correção", description = "Só NF-e AUTORIZADA; texto de 15 a 1000 caracteres; até 20 por nota. "
            + "Homologada (cStat 135) ou rejeitada, a tentativa fica registrada (201); a SEFAZ não aceita correção de valor, destinatário, data ou quantidade")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Evento processado pela SEFAZ (HOMOLOGADA ou REJEITADA)"),
            @ApiResponse(responseCode = "404", description = "Nota fiscal não encontrada", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "409", description = "Nota não está AUTORIZADA", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "422", description = "Limite de 20 cartas, certificado/ambiente não configurado", content = @Content(schema = @Schema(implementation = ProblemDetail.class))),
            @ApiResponse(responseCode = "502", description = "Falha de comunicação com a SEFAZ — nada registrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public ResponseEntity<CartaCorrecaoResponse> corrigir(@PathVariable Long notaId, @Valid @RequestBody CartaCorrecaoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.corrigir(notaId, request));
    }

    @Operation(summary = "Baixar o XML de retorno da SEFAZ do evento")
    @GetMapping(value = "/{cartaId}/xml", produces = MediaType.APPLICATION_XML_VALUE)
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public ResponseEntity<String> baixarXml(@PathVariable Long notaId, @PathVariable Long cartaId) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"cce-nfe-" + notaId + "-" + cartaId + ".xml\"")
                .body(service.buscarXml(notaId, cartaId));
    }
}
