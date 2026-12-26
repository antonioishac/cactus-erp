package br.com.cactusdigital.erp.cadastro.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ProdutoRotulagemDTO(
        @NotNull @Pattern(regexp = "G|ML") String unidadeBase,
        @NotNull @Positive BigDecimal porcao,
        @Size(max = 60) String medidaCaseira,
        @Size(max = 30) String porcoesEmbalagem,
        @PositiveOrZero BigDecimal valorEnergetico,
        @PositiveOrZero BigDecimal carboidratos,
        @PositiveOrZero BigDecimal acucaresTotais,
        @PositiveOrZero BigDecimal acucaresAdicionados,
        @PositiveOrZero BigDecimal proteinas,
        @PositiveOrZero BigDecimal gordurasTotais,
        @PositiveOrZero BigDecimal gordurasSaturadas,
        @PositiveOrZero BigDecimal gordurasTrans,
        @PositiveOrZero BigDecimal fibra,
        @PositiveOrZero BigDecimal sodio,
        @Size(max = 2000) String ingredientes,
        @Size(max = 500) String alergenicos,
        @Size(max = 500) String podeConter,
        Boolean contemGluten,
        Boolean contemLactose,
        @Size(max = 300) String conservacao,
        boolean altoAcucar,
        boolean altoGorduraSaturada,
        boolean altoSodio) {
}
