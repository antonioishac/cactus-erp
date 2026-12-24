package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/** Entrada por XML da NF-e no gestao-compras-service: 1 {@code ContaPagar} por duplicata. */
public record GerarContasPagarDeNfeRequest(
        @NotNull Long importacaoId,
        @NotNull Long empresaId,
        @NotNull Long fornecedorId,
        @NotNull LocalDate dataEmissao,
        @NotBlank @Size(max = 9) String numeroNota,
        @NotEmpty @Valid List<ParcelaCompraRequest> parcelas) {
}
