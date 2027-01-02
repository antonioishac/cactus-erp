package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.ModeloVendaOnline;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** {@code lojaId} nulo = todas as lojas; {@code ufDestino} nula = qualquer UF. */
public record DocumentoVendaOnlineDto(
        @NotNull Long empresaId,
        Long lojaId,
        @Pattern(regexp = "[A-Za-z]{2}", message = "UF com 2 letras") String ufDestino,
        @NotNull ModeloVendaOnline modelo) {
}
