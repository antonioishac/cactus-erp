package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record CustoProdutoRequest(@NotNull @Positive BigDecimal valorCusto) {
}
