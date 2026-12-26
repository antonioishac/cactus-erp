package br.com.cactusdigital.erp.producao.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Operação do roteiro. O tempo de execução é por receita (rendimento); o de preparação, por ordem. */
public record OperacaoDto(@NotNull Long centroId, @NotBlank @Size(max = 150) String descricao,
        @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal tempoPreparacaoMin,
        @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 4) BigDecimal tempoExecucaoMin) {
}
