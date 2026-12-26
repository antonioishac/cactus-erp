package br.com.cactusdigital.erp.estoque.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Composição completa de um produto montado na venda; lista vazia remove. {@code quantidade} é por unidade vendida. */
public record ComposicaoVendaRequest(@NotNull Long empresaId, @NotNull Long produtoId, @NotNull List<@Valid Item> itens) {

    public record Item(@NotNull Long componenteId, @NotNull @DecimalMin("0.000000001") BigDecimal quantidade,
            int versao, @NotNull LocalDate vigenciaInicio, LocalDate vigenciaFim) {
    }
}
