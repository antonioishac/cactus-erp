package br.com.cactusdigital.erp.producao.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * {@code chave} identifica o apontamento: reenviar a mesma não baixa o estoque de novo. Sem {@code consumos}, o consumo é
 * proporcional ao previsto para (boa + refugo). Só com {@code validade}, o código do lote é gerado (OPn-aaaammdd).
 */
public record ApontamentoRequest(@NotBlank @Size(max = 64) String chave,
        @NotNull @DecimalMin("0") BigDecimal quantidadeBoa, @DecimalMin("0") BigDecimal quantidadeRefugo,
        @Size(max = 250) String motivoRefugo, List<@Valid Consumo> consumos,
        List<@Valid Hora> horas, @Size(max = 60) String lote, java.time.LocalDate validade, List<@Valid Coproduto> coprodutos) {

    /** Saiu junto do produto da ordem; {@code percentualCusto} nulo ou zero = subproduto sem custo. */
    public record Coproduto(@NotNull Long produtoId, @NotNull @DecimalMin(value = "0.000001") BigDecimal quantidade,
            @DecimalMin("0") BigDecimal percentualCusto) {
    }

    /** Tempo real por centro; sem nenhuma, vale o previsto proporcional. */
    public record Hora(@NotNull Long centroId, @NotNull @DecimalMin("0") BigDecimal minutos) {
    }

    public record Consumo(@NotNull Long produtoId, @NotNull @DecimalMin("0") BigDecimal quantidade) {
    }
}
