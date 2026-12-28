package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ConfigPagamentoRequest(
        @NotNull @Min(1) @Max(24) Integer parcelasMax,
        @NotNull @Min(1) @Max(24) Integer parcelasSemJuros,
        @NotNull @DecimalMin("0.0") @DecimalMax("20.0") BigDecimal jurosMensalPercent,
        @NotNull @DecimalMin("1.00") BigDecimal parcelaMinima,
        @NotNull @Min(5) @Max(1440) Integer pixExpiracaoMinutos,
        @NotNull @Min(1) @Max(30) Integer boletoVencimentoDias,
        @NotNull @DecimalMin("0.01") BigDecimal antifraudeValorAnalise,
        @NotNull @DecimalMin("0.01") BigDecimal antifraudeValorRecusa,
        Boolean pixAtivo, Boolean cartaoAtivo, Boolean boletoAtivo,
        /** nulo mantém o valor atual */
        Boolean naEntregaAtivo) {
}
