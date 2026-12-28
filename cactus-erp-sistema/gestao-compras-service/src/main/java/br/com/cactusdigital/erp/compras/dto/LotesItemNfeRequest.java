package br.com.cactusdigital.erp.compras.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record LotesItemNfeRequest(@NotNull @Size(max = 50) List<@Valid Lote> lotes) {

    public record Lote(@NotBlank @Size(max = 60) String codigo, @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
            LocalDate dataFabricacao, LocalDate dataValidade) {
    }
}
