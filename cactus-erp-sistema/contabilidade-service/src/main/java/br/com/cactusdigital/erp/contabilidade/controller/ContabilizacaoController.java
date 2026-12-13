package br.com.cactusdigital.erp.contabilidade.controller;

import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.LancamentoContabilResponse;
import br.com.cactusdigital.erp.contabilidade.dto.ResultadoContabilizacao;
import br.com.cactusdigital.erp.contabilidade.service.ContabilizacaoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Contabilização Automática", description = "Gera lançamento contábil a partir de um evento de negócio, aplicando a regra da empresa")
@RestController
@RequestMapping("/api/v1/contabilizacao")
@RequiredArgsConstructor
public class ContabilizacaoController {

    private final ContabilizacaoService service;

    @Operation(summary = "Contabilizar um evento de negócio",
            description = "Idempotente por (empresa, evento, origemId): reenvio devolve o lançamento já gerado com 200, sem duplicar")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Lançamento gerado"),
            @ApiResponse(responseCode = "200", description = "Origem já contabilizada — devolve o lançamento existente"),
            @ApiResponse(responseCode = "422", description = "Sem regra ativa para o evento, ou regra com contas inválidas", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/eventos")
    @PreAuthorize("hasAuthority('CONTABIL_LANCAR')")
    public ResponseEntity<LancamentoContabilResponse> contabilizar(@Valid @RequestBody ContabilizarEventoRequest request) {
        ResultadoContabilizacao resultado = service.contabilizar(request);
        return ResponseEntity.status(resultado.criado() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.lancamento());
    }
}
