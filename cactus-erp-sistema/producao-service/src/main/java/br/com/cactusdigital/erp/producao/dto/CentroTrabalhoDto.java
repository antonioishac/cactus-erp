package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CentroTrabalhoDto(Long id, @NotNull Long empresaId, @NotBlank @Size(max = 100) String nome,
        @NotNull @DecimalMin("0") @DecimalMax("9999") BigDecimal capacidadeHorasDia,
        @NotNull @DecimalMin("0") @Digits(integer = 12, fraction = 6) BigDecimal custoHora, Situacao situacao,
        @DecimalMin("0") @Digits(integer = 12, fraction = 6) BigDecimal custoMaquinaHora,
        @DecimalMin("0") @Digits(integer = 12, fraction = 6) BigDecimal custoIndiretoHora) {
}
