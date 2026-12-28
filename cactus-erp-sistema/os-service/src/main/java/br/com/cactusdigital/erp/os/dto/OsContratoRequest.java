package br.com.cactusdigital.erp.os.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record OsContratoRequest(
        @NotNull Long empresaId,
        @NotNull Long clienteId,
        Long colaboradorId,
        @NotNull Long osStatusId,
        @NotBlank @Size(max = 250) String descricao,
        @PositiveOrZero BigDecimal valor,
        @NotNull @Min(1) @Max(60) Integer intervaloMeses,
        @NotNull LocalDate proximaData,
        boolean ativo) {
}
