package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

/**
 * Reembolso de um pagamento; sem {@code valor} devolve todo o saldo. {@code jaReembolsado} é o total que quem pede viu
 * reembolsado: se já mudou (clique repetido, outro usuário), o pedido é recusado com 409 em vez de devolver duas vezes.
 */
public record ReembolsoPagamentoRequest(@DecimalMin("0.01") BigDecimal valor, @DecimalMin("0") BigDecimal jaReembolsado) {
}
