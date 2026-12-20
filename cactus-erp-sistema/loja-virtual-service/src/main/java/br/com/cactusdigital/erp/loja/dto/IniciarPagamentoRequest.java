package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Corpo (opcional) do início do pagamento. Sem corpo, paga pela forma escolhida no checkout (PIX/boleto). Cartão exige
 * {@code cartaoToken} (obtido em {@code POST /api/v1/pagamentos/cartao/tokens} — o número do cartão nunca passa por este
 * endpoint). {@code formaPagamento} troca a forma antes de pagar (ex.: o PIX expirou e o comprador quer o cartão).
 */
public record IniciarPagamentoRequest(
        FormaPagamentoLoja formaPagamento,
        @Size(max = 60) String cartaoToken,
        @Min(1) @Max(24) Integer parcelas) {
}
