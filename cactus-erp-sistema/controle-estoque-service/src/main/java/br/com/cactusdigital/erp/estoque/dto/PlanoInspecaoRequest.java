package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record PlanoInspecaoRequest(@NotNull Long empresaId, @NotNull Long produtoId, @NotBlank @Size(max = 1000) String instrucoes,
        boolean inspecionarProducao, boolean inspecionarCompra, boolean ativo,
        @DecimalMin("0.01") @DecimalMax("100") BigDecimal amostraPercentual, boolean exigirChecklist) {
}
