package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** {@code bandeira} em branco = taxa padrão da empresa para a modalidade ("TODAS"). */
public record TaxaAdquirenciaRequest(
        @NotNull Long empresaId,
        @Size(max = 30) String bandeira,
        @NotNull ModalidadeRecebivel modalidade,
        @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal percentualTaxa,
        @Min(0) @Max(365) Integer prazoDias) {
}
