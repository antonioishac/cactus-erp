package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.ItemCombo;
import br.com.cactusdigital.erp.loja.entity.TipoOferta;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class OfertaDtos {

    private OfertaDtos() {
    }

    public record Request(@NotNull Long lojaId, @NotNull TipoOferta tipo, @NotBlank @Size(max = 80) String nome,
            List<@NotNull @Min(1) @Max(7) Integer> diasSemana, LocalTime horaInicio, LocalTime horaFim,
            LocalDate dataInicio, LocalDate dataFim,
            @DecimalMin("1") @DecimalMax("90") BigDecimal descontoPercentual, @DecimalMin("0.01") BigDecimal precoCombo,
            Long produtoLojaId, Long categoriaLojaId, List<@NotNull @Valid ItemCombo> itens, Integer pagueQuantidade) {
    }

    public record Response(Long id, Long lojaId, TipoOferta tipo, String nome, Situacao situacao, List<Integer> diasSemana,
            LocalTime horaInicio, LocalTime horaFim, LocalDate dataInicio, LocalDate dataFim, BigDecimal descontoPercentual,
            BigDecimal precoCombo, Long produtoLojaId, Long categoriaLojaId, List<ItemCombo> itens,
            Integer pagueQuantidade) {
    }

    public record ItemVitrine(Long varianteId, Long produtoId, String nome, String sku, int quantidade,
            boolean exigeOpcao) {
    }

    /** {@code precoNormal} e {@code itens} só no combo; {@code escopoNome} só no preço por horário. */
    public record Vitrine(Long id, TipoOferta tipo, String nome, boolean ativaAgora, List<Integer> diasSemana,
            LocalTime horaInicio, LocalTime horaFim, BigDecimal descontoPercentual, String escopoNome,
            BigDecimal precoCombo, BigDecimal precoNormal, List<ItemVitrine> itens) {
    }
}
