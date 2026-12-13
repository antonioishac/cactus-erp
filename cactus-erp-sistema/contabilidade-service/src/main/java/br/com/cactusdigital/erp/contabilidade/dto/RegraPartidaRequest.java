package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Partida de uma regra: {@code percentual} (padrão 100) de {@code baseValor} (padrão TOTAL) na conta/centro de custo. */
public record RegraPartidaRequest(
        @NotNull TipoPartida tipoPartida,
        @NotNull Long contaId,
        Long centroCustoId,
        BaseValorPartida baseValor,
        @DecimalMin(value = "0.000001") @DecimalMax("100") BigDecimal percentual) {
}
