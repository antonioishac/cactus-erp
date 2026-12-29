package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ReceberPedidoLojaRequest(@NotNull Long contaBancariaId, LocalDate dataRecebimento) {
}
