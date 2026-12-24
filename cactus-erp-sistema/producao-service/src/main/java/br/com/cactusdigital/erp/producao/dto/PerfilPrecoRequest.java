package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record PerfilPrecoRequest(
        @NotNull Long empresaId,
        @NotBlank @Size(max = 100) String nome,
        @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 4) BigDecimal impostosPercentual,
        @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 4) BigDecimal taxasPercentual,
        @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 4) BigDecimal despesasPercentual,
        @NotNull @DecimalMin("0") @Digits(integer = 3, fraction = 4) BigDecimal lucroPercentual,
        Situacao situacao) {
}
