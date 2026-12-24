package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;

public record PontoReposicaoRequest(
        @DecimalMin("0") BigDecimal estoqueMinimo,
        @DecimalMin("0") BigDecimal estoqueMaximo,
        @DecimalMin("0") BigDecimal pontoPedido) {
}
