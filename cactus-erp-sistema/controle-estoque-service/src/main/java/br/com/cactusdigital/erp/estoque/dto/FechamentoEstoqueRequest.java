package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** {@code dataLimite} nula reabre. */
public record FechamentoEstoqueRequest(@NotNull Long empresaId, LocalDate dataLimite, @Size(max = 200) String observacao) {
}
