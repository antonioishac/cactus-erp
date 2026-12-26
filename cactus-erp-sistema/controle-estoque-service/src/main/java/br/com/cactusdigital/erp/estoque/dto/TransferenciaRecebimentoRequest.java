package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Conferência do destino. O motivo é obrigatório quando falta mercadoria. */
public record TransferenciaRecebimentoRequest(
        @NotNull @DecimalMin("0") BigDecimal quantidadeRecebida,
        @Size(max = 250) String motivoDivergencia) {
}
