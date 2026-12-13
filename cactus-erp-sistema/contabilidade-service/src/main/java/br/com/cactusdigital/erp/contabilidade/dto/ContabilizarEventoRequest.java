package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Evento de negócio a contabilizar; {@code origemId} (id da venda/compra/baixa no serviço de origem) é a chave de idempotência. */
public record ContabilizarEventoRequest(
        @NotNull Long empresaId,
        @NotNull EventoContabil evento,
        @NotNull Long origemId,
        @NotNull @DecimalMin(value = "0.000001", message = "O valor do evento precisa ser maior que zero") BigDecimal valor,
        @NotNull LocalDate dataLancamento,
        @Size(max = 30) String numeroDocumento) {
}
