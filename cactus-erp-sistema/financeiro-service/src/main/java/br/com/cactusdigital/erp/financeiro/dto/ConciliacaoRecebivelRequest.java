package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Conciliação simples: marca um recebível já RECEBIDO como conferido contra o extrato/relatório da adquirente. */
public record ConciliacaoRecebivelRequest(
        @NotNull LocalDate dataConciliacao,
        @Size(max = 100) String referencia) {
}
