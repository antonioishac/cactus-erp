package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.DecimalMin;

import java.math.BigDecimal;

/** {@code quantidade} vazia = todo o pendente. {@code aprovadorId} só vale para o descarte acima do limite. */
public record BaixaBloqueioRequest(@DecimalMin("0.000001") BigDecimal quantidade, Long aprovadorId) {
}
