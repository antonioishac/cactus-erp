package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

/** Reembolso de um pagamento; sem {@code valor} devolve todo o saldo. */
public record ReembolsoPagamentoRequest(@DecimalMin("0.01") BigDecimal valor) {
}
