package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

/** {@code origem = "FICHA"} identifica no histórico o custo gravado a partir da ficha técnica. */
public record CustoProdutoRequest(@NotNull @Positive BigDecimal valorCusto, @Pattern(regexp = "FICHA") String origem) {
}
