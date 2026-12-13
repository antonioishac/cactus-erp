package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Pagamento de cartão/PIX de uma venda do PDV. {@code tefTransacaoId} nulo = PDV sem TEF: a chave de idempotência
 * vira {@code R<registroDaVenda>-<ordem>}. {@code parcelas} só vale para crédito (nulo = à vista).
 */
public record RecebivelPdvPagamentoRequest(
        @Min(1) int ordem,
        @NotBlank @Size(max = 2) String codigoPagamentoNfce,
        @NotNull @DecimalMin("0.01") BigDecimal valor,
        @Size(max = 30) String tefTransacaoId,
        @Size(max = 30) String bandeira,
        @Size(max = 10) String adquirente,
        @Size(max = 30) String nsu,
        @Size(max = 20) String autorizacao,
        @Min(1) Integer parcelas) {
}
