package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Quanto o evento passou a valer (valor final, não a diferença), o que torna o reenvio inofensivo. */
public record AjustarEventoRequest(
        @NotNull Long empresaId,
        @NotNull EventoContabil evento,
        @NotNull Long origemId,
        @NotNull @DecimalMin("0.000001") BigDecimal valorFinal,
        @NotBlank @Size(max = 250) String motivo) {
}
