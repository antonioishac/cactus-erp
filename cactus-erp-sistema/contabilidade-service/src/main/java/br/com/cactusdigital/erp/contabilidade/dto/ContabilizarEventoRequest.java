package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Evento de negócio a contabilizar; {@code origemId} (id da venda/compra/baixa no serviço de origem) é a chave de idempotência.
 * Componentes opcionais ({@code principal}, {@code juros}, {@code multa}, {@code desconto}) alimentam regras com partidas por
 * base de valor: {@code valor = principal + juros + multa - desconto}. Sem principal informado, ele é derivado do valor.
 */
public record ContabilizarEventoRequest(
        @NotNull Long empresaId,
        @NotNull EventoContabil evento,
        @NotNull Long origemId,
        @NotNull @DecimalMin(value = "0.000001", message = "O valor do evento precisa ser maior que zero") BigDecimal valor,
        @NotNull LocalDate dataLancamento,
        @Size(max = 30) String numeroDocumento,
        @DecimalMin(value = "0", message = "O principal não pode ser negativo") BigDecimal principal,
        @DecimalMin(value = "0", message = "Os juros não podem ser negativos") BigDecimal juros,
        @DecimalMin(value = "0", message = "A multa não pode ser negativa") BigDecimal multa,
        @DecimalMin(value = "0", message = "O desconto não pode ser negativo") BigDecimal desconto) {

    /** Forma antiga (sem componentes) — mantida para clientes e testes existentes. */
    public ContabilizarEventoRequest(Long empresaId, EventoContabil evento, Long origemId, BigDecimal valor,
                                     LocalDate dataLancamento, String numeroDocumento) {
        this(empresaId, evento, origemId, valor, dataLancamento, numeroDocumento, null, null, null, null);
    }
}
