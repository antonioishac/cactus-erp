package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.CartaoTokenResponse;
import br.com.cactusdigital.erp.loja.dto.IniciarPagamentoRequest;
import br.com.cactusdigital.erp.loja.dto.PagamentoResponse;
import br.com.cactusdigital.erp.loja.dto.ParcelamentoResponse;
import br.com.cactusdigital.erp.loja.dto.TokenizarCartaoRequest;
import br.com.cactusdigital.erp.loja.gateway.WebhookRequest;
import br.com.cactusdigital.erp.loja.service.CartaoTokenService;
import br.com.cactusdigital.erp.loja.service.PagamentoService;
import br.com.cactusdigital.erp.loja.service.WebhookPagamentoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Checkout v2 público. A credencial do comprador é o token do carrinho; o webhook do provedor é autenticado por
 * assinatura HMAC no cabeçalho {@code X-Assinatura}, não por JWT. Contrato completo em
 * {@code docs/claude/ecommerce-roadmap.md}, seção "Checkout v2".
 */
@Tag(name = "Pagamento (público)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PagamentoController {

    private final PagamentoService service;
    private final CartaoTokenService tokenService;
    private final WebhookPagamentoService webhookService;

    @Operation(summary = "Iniciar o pagamento do pedido gerado por este carrinho",
            description = "PIX/boleto: sem corpo. Cartão: corpo com cartaoToken e parcelas. Idempotente: Idempotency-Key repetida "
                    + "ou cobrança em aberto da mesma forma devolve o mesmo pagamento")
    @PostMapping("/carrinhos/{token}/pagamento")
    public ResponseEntity<PagamentoResponse> iniciar(@PathVariable String token,
            @RequestHeader(value = "Idempotency-Key", required = false) String chaveIdempotencia,
            @Valid @RequestBody(required = false) IniciarPagamentoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.iniciar(token, chaveIdempotencia, request));
    }

    @Operation(summary = "Situação do pagamento mais recente do pedido", description = "Para o polling da tela do PIX")
    @GetMapping("/carrinhos/{token}/pagamento")
    public PagamentoResponse consultar(@PathVariable String token) {
        return service.consultar(token);
    }

    @Operation(summary = "Opções de parcelamento no cartão para o total do pedido")
    @GetMapping("/carrinhos/{token}/pagamento/parcelamento")
    public ParcelamentoResponse parcelamento(@PathVariable String token) {
        return service.parcelamento(token);
    }

    @Operation(summary = "QR Code (PNG) do PIX do pedido")
    @GetMapping(value = "/carrinhos/{token}/pagamento/qrcode.png", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> qrCode(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.qrCodePng(token));
    }

    @Operation(summary = "Simular o aviso de pagamento do banco (só no provedor simulado, fora de produção)")
    @PostMapping("/carrinhos/{token}/pagamento/simular-confirmacao")
    public PagamentoResponse simularConfirmacao(@PathVariable String token) {
        return service.simularConfirmacao(token);
    }

    @Operation(summary = "Tokenizar cartão (provedor simulado)",
            description = "Valida Luhn, bandeira, validade e CVV; devolve token de 30 min. Número e CVV nunca são gravados")
    @PostMapping("/pagamentos/cartao/tokens")
    public ResponseEntity<CartaoTokenResponse> tokenizar(@Valid @RequestBody TokenizarCartaoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(tokenService.tokenizar(request));
    }

    @Operation(summary = "Webhook do provedor de pagamento",
            description = "Corpo bruto do provedor + assinatura em X-Assinatura. Idempotente por referência; todo envio fica registrado")
    @PostMapping("/pagamentos/webhook/{gateway}")
    public ResponseEntity<Void> webhook(
            @PathVariable String gateway, @RequestBody String corpo,
            @RequestHeader HttpHeaders cabecalhos, @RequestParam Map<String, String> parametros) {
        webhookService.receber(gateway, new WebhookRequest(corpo, cabecalhos.toSingleValueMap(), parametros));
        return ResponseEntity.ok().build();
    }
}
