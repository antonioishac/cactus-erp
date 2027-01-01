package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.common.text.Moeda;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Baixa manual (repasse recebido). {@code valorRecebido} nulo = valor líquido do recebível. */
public record BaixaRecebivelRequest(
        @NotNull LocalDate dataRecebimento,
        @DecimalMin("0.01") BigDecimal valorRecebido,
        Long contaBancariaId,
        @Size(max = 250) String observacao) {

    public BaixaRecebivelRequest {
        valorRecebido = Moeda.centavos(valorRecebido);
    }
}
