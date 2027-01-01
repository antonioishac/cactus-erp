package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.ConfigPagamentoRequest;
import br.com.cactusdigital.erp.loja.dto.ConfigPagamentoResponse;
import br.com.cactusdigital.erp.loja.dto.DecisaoAnaliseRequest;
import br.com.cactusdigital.erp.loja.dto.PagamentoResponse;
import br.com.cactusdigital.erp.loja.dto.ReembolsoPagamentoRequest;
import br.com.cactusdigital.erp.loja.dto.WebhookPagamentoResponse;
import br.com.cactusdigital.erp.loja.entity.SituacaoWebhook;
import br.com.cactusdigital.erp.loja.service.ConfigPagamentoService;
import br.com.cactusdigital.erp.loja.service.PagamentoGestaoService;
import br.com.cactusdigital.erp.loja.service.WebhookPagamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Gestão de pagamentos pelo lojista/staff: reembolso, análise do antifraude, webhooks e regras de pagamento da loja. */
@Tag(name = "Pagamentos (gestão)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PagamentoGestaoController {

    private final PagamentoGestaoService gestao;
    private final WebhookPagamentoService webhooks;
    private final ConfigPagamentoService config;
    private final EscopoLoja escopo;

    @Operation(summary = "Pagamentos de um pedido")
    @GetMapping("/pagamentos/pedido/{pedidoId}")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<PagamentoResponse> doPedido(@PathVariable Long pedidoId) {
        return gestao.doPedido(pedidoId);
    }

    @Operation(summary = "Reembolsar pagamento (total ou parcial)", description = "Sem valor devolve todo o saldo; não cancela o pedido")
    @PostMapping("/pagamentos/{id}/reembolso")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PagamentoResponse reembolsar(@PathVariable Long id, @Valid @RequestBody(required = false) ReembolsoPagamentoRequest request) {
        return gestao.reembolsar(id, request == null ? null : request.valor(),
                request == null ? null : request.jaReembolsado());
    }

    @Operation(summary = "Decidir pagamento retido pelo antifraude (EM_ANALISE)")
    @PostMapping("/pagamentos/{id}/analise")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PagamentoResponse decidir(@PathVariable Long id, @Valid @RequestBody DecisaoAnaliseRequest request) {
        return gestao.decidirAnalise(id, request.aprovar(), request.motivo());
    }

    @Operation(summary = "Webhooks de pagamento recebidos", description = "Só a plataforma; filtre por situação (ERRO, REJEITADO...)")
    @GetMapping("/pagamentos/webhooks")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PageResponse<WebhookPagamentoResponse> listarWebhooks(@RequestParam(required = false) SituacaoWebhook situacao, Pageable pageable) {
        escopo.exigirStaff();
        return PageResponse.of(webhooks.listar(situacao, pageable));
    }

    @Operation(summary = "Reprocessar webhook com erro", description = "Reaplica o corpo gravado (assinatura já validada)")
    @PostMapping("/pagamentos/webhooks/{id}/reprocessar")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public WebhookPagamentoResponse reprocessar(@PathVariable Long id) {
        escopo.exigirStaff();
        return webhooks.reprocessar(id);
    }

    @Operation(summary = "Regras de pagamento da loja", description = "Parcelamento, validade do PIX/boleto e limites do antifraude")
    @GetMapping("/lojas/{lojaId}/config-pagamento")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public ConfigPagamentoResponse consultarConfig(@PathVariable Long lojaId) {
        return config.consultar(lojaId);
    }

    @Operation(summary = "Alterar as regras de pagamento da loja")
    @PutMapping("/lojas/{lojaId}/config-pagamento")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public ConfigPagamentoResponse salvarConfig(@PathVariable Long lojaId, @Valid @RequestBody ConfigPagamentoRequest request) {
        return config.salvar(lojaId, request);
    }
}
