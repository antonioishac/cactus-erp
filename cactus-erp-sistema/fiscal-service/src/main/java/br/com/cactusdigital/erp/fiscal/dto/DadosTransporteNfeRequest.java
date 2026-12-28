package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

/** Saída e volumes da NF-e. Substitui o conjunto: campo nulo apaga o valor anterior. */
public record DadosTransporteNfeRequest(
        @FutureOrPresent Instant dataSaida,
        @Positive Integer volumesQuantidade,
        @Size(max = 60) String volumesEspecie,
        @PositiveOrZero @Digits(integer = 12, fraction = 3) BigDecimal pesoLiquido,
        @PositiveOrZero @Digits(integer = 12, fraction = 3) BigDecimal pesoBruto) {
}
