package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.producao.entity.OrigemOrdem;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record OrdemRequest(@NotNull Long fichaId, @NotNull @DecimalMin("0.000001") BigDecimal quantidade,
        @NotNull Long depositoInsumoId, @NotNull Long depositoAcabadoId, OrigemOrdem origem, Long origemId,
        LocalDate dataPrevista, @Size(max = 1000) String observacao) {
}
