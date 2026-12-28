package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.TipoContaContabil;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.YearMonth;

public final class OrcamentoDtos {

    private OrcamentoDtos() {
    }

    /** {@code valor} zero apaga o orçamento daquela conta/mês/centro. */
    public record Request(@NotNull Long empresaId, @NotNull YearMonth competencia, @NotNull Long contaId,
            Long centroCustoId, @NotNull @DecimalMin("0") BigDecimal valor) {
    }

    /** {@code desvio} = realizado − orçado; {@code percentual} é nulo sem orçamento. */
    public record Linha(Long contaId, String codigo, String nome, TipoContaContabil tipo, BigDecimal orcado,
            BigDecimal realizado, BigDecimal desvio, BigDecimal percentual) {
    }
}
