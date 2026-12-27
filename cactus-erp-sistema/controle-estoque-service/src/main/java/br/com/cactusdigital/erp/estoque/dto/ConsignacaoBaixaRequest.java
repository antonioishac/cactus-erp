package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ConsignacaoBaixaRequest(@NotNull @DecimalMin("0.000001") BigDecimal quantidade) {
}
