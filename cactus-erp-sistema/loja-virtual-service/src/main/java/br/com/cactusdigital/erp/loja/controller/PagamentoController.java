package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.PagamentoResponse;
import br.com.cactusdigital.erp.loja.service.PagamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import br.com.cactusdigital.erp.loja.gateway.WebhookRequest;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Pagamento online. Duas rotas públicas: iniciar pelo token do carrinho (credencial do comprador anônimo) e o webhook
 * do provedor (autenticado por assinatura HMAC no cabeçalho {@code X-Assinatura}, não por JWT).
 */
@Tag(name = "Pagamento (público)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PagamentoController {

    private final PagamentoService service;

    @Operation(summary = "Iniciar o pagamento do pedido gerado por este carrinho",
            description = "Idempotente: se já existe cobrança pendente, devolve a mesma")
    @PostMapping("/carrinhos/{token}/pagamento")
    public ResponseEntity<PagamentoResponse> iniciar(@PathVariable String token) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.iniciar(token));
    }

    @Operation(summary = "Webhook do provedor de pagamento",
            description = "Corpo bruto do provedor + assinatura em X-Assinatura. Idempotente por referência")
    @PostMapping("/pagamentos/webhook/{gateway}")
    public ResponseEntity<Void> webhook(
            @PathVariable String gateway, @RequestBody String corpo,
            @RequestHeader HttpHeaders cabecalhos, @RequestParam Map<String, String> parametros) {
        service.processarWebhook(gateway, new WebhookRequest(corpo, cabecalhos.toSingleValueMap(), parametros));
        return ResponseEntity.ok().build();
    }
}
