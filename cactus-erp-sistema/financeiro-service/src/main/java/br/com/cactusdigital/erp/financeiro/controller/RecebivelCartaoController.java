package br.com.cactusdigital.erp.financeiro.controller;

import br.com.cactusdigital.erp.financeiro.dto.BaixaRecebivelRequest;
import br.com.cactusdigital.erp.financeiro.dto.ConciliacaoRecebivelRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebivelCartaoResponse;
import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import br.com.cactusdigital.erp.financeiro.service.RecebivelCartaoService;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Recebíveis de cartão/PIX", description = "Parcelas a receber da adquirente geradas pelas vendas do PDV")
@RestController
@RequestMapping("/api/v1/recebiveis-cartao")
@RequiredArgsConstructor
public class RecebivelCartaoController {

    private final RecebivelCartaoService service;

    @Operation(summary = "Listar recebíveis de cartão/PIX", description = "Todos os filtros são opcionais; ordenação padrão por vencimento")
    @ApiResponse(responseCode = "200", description = "Página de recebíveis")
    @GetMapping
    @PreAuthorize("hasAuthority('FINANCEIRO_CONSULTAR')")
    public PageResponse<RecebivelCartaoResponse> listar(
            @RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) SituacaoRecebivel situacao,
            @RequestParam(required = false) ModalidadeRecebivel modalidade,
            @RequestParam(required = false) String bandeira,
            @RequestParam(required = false) String adquirente,
            @RequestParam(required = false) String nsu,
            @RequestParam(required = false) String autorizacao,
            @RequestParam(required = false) String pdvDispositivoId,
            @RequestParam(required = false) Long vendaRegistroId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vencimentoDe,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vencimentoAte,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vendaDe,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vendaAte,
            @RequestParam(required = false) Boolean conciliado,
            @PageableDefault(size = 20, sort = "dataVencimento") Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, situacao, modalidade, bandeira, adquirente, nsu, autorizacao, pdvDispositivoId,
                vendaRegistroId, vencimentoDe, vencimentoAte, vendaDe, vendaAte, conciliado, pageable));
    }

    @Operation(summary = "Buscar recebível por id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recebível encontrado"),
            @ApiResponse(responseCode = "404", description = "Recebível não encontrado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANCEIRO_CONSULTAR')")
    public RecebivelCartaoResponse buscarPorId(@PathVariable Long id) {
        return service.buscarPorId(id);
    }

    @Operation(summary = "Baixa manual do recebível (repasse recebido)", description = "valorRecebido nulo = valor líquido. Só A_RECEBER pode ser baixado")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recebível baixado"),
            @ApiResponse(responseCode = "409", description = "Já recebido ou cancelado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping("/{id}/baixa")
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public RecebivelCartaoResponse baixar(@PathVariable Long id, @Valid @RequestBody BaixaRecebivelRequest request) {
        return service.baixar(id, request);
    }

    @Operation(summary = "Conciliação simples do recebível", description = "Marca um recebível RECEBIDO como conferido contra o extrato/relatório da adquirente")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recebível conciliado"),
            @ApiResponse(responseCode = "409", description = "Não recebido ou já conciliado", content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PatchMapping("/{id}/conciliacao")
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public RecebivelCartaoResponse conciliar(@PathVariable Long id, @Valid @RequestBody ConciliacaoRecebivelRequest request) {
        return service.conciliar(id, request);
    }
}
