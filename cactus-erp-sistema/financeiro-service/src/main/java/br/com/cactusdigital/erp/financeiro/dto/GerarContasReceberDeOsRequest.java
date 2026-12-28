package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;

/** Chamado pelo {@code os-service} ao encerrar uma OS. */
public record GerarContasReceberDeOsRequest(
        @NotNull Long osId,
        @NotNull Long empresaId,
        @NotNull Long clienteId,
        @NotNull LocalDate dataEmissao,
        @NotEmpty @Valid List<ParcelaVendaRequest> parcelas) {
}
