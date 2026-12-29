package br.com.cactusdigital.erp.vendas.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record NfeCanceladaRequest(@NotNull Long numero, @NotNull Instant canceladaEm) {
}
