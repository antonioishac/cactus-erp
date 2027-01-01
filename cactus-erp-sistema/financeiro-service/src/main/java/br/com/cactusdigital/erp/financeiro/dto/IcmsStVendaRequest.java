package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.common.text.Moeda;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record IcmsStVendaRequest(@NotNull Long empresaId, @NotNull Long clienteId, @NotNull @Positive BigDecimal valor) {

    public IcmsStVendaRequest {
        valor = Moeda.centavos(valor);
    }
}
