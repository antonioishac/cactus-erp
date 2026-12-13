package br.com.cactusdigital.erp.financeiro.controller;

import br.com.cactusdigital.erp.financeiro.dto.EstornoRecebiveisVendaPdvRequest;
import br.com.cactusdigital.erp.financeiro.dto.EstornoRecebiveisVendaPdvResponse;
import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvRequest;
import br.com.cactusdigital.erp.financeiro.dto.RecebiveisVendaPdvResponse;
import br.com.cactusdigital.erp.financeiro.service.RecebivelCartaoPdvService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "PDV — Recebíveis de cartão/PIX", description = "Chamado pelo vendas-service ao registrar/cancelar uma venda do PDV")
@RestController
@RequestMapping("/api/v1/pdv/vendas/recebiveis")
@RequiredArgsConstructor
public class PdvRecebivelController {

    private final RecebivelCartaoPdvService service;

    @Operation(summary = "Gerar os recebíveis (um por parcela) dos pagamentos de cartão/PIX de uma venda do PDV",
            description = "Idempotente por (dispositivo, tefTransacaoId, parcela): repetir a chamada não duplica (jaExistentes > 0)")
    @ApiResponse(responseCode = "200", description = "Parcelas geradas e ignoradas")
    @PostMapping
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public RecebiveisVendaPdvResponse gerar(@Valid @RequestBody RecebiveisVendaPdvRequest request) {
        try {
            return service.gerar(request);
        } catch (DataIntegrityViolationException concorrencia) {
            // Duas entregas simultâneas da mesma venda: o UNIQUE do banco barrou a segunda (sem duplicar dinheiro).
            // Repetir em nova transação enxerga as parcelas já gravadas e responde de forma idempotente.
            return service.gerar(request);
        }
    }

    @Operation(summary = "Estornar (cancelar) os recebíveis de uma venda do PDV cancelada",
            description = "Idempotente: só cancela o que ainda não está CANCELADO (cancelados = 0 na repetição)")
    @ApiResponse(responseCode = "200", description = "Quantidade cancelada agora")
    @PostMapping("/estorno")
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public EstornoRecebiveisVendaPdvResponse estornar(@Valid @RequestBody EstornoRecebiveisVendaPdvRequest request) {
        return service.estornar(request);
    }
}
