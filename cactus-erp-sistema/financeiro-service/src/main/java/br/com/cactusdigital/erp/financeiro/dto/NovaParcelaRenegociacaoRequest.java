package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.common.text.Moeda;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record NovaParcelaRenegociacaoRequest(
        @NotNull LocalDate dataVencimento,
        @NotNull @DecimalMin(value = "0.000001") BigDecimal valor) {

    public NovaParcelaRenegociacaoRequest {
        valor = Moeda.centavos(valor);
    }
}
