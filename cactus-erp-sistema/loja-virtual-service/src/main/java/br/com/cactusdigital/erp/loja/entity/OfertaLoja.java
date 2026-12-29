package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Preço por dia/horário (HORARIO), itens com preço fechado (COMBO) ou leve X pague Y de um item (LEVE_PAGUE). */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "oferta_loja")
public class OfertaLoja extends BaseEntity {

    @Column(name = "loja_id", nullable = false)
    private Long lojaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 10)
    private TipoOferta tipo;

    @Column(name = "nome", nullable = false, length = 80)
    private String nome;

    @Column(name = "situacao", nullable = false, length = 1)
    @lombok.Builder.Default
    private Situacao situacao = Situacao.ATIVO;

    @Column(name = "dias_semana", length = 20)
    private String diasSemana;

    @Column(name = "hora_inicio")
    private LocalTime horaInicio;

    @Column(name = "hora_fim")
    private LocalTime horaFim;

    @Column(name = "data_inicio")
    private LocalDate dataInicio;

    @Column(name = "data_fim")
    private LocalDate dataFim;

    @Column(name = "desconto_percentual", precision = 5, scale = 2)
    private BigDecimal descontoPercentual;

    @Column(name = "preco_combo", precision = 18, scale = 2)
    private BigDecimal precoCombo;

    @Column(name = "pague_quantidade")
    private Integer pagueQuantidade;

    @Column(name = "produto_loja_id")
    private Long produtoLojaId;

    @Column(name = "categoria_loja_id")
    private Long categoriaLojaId;

    @Convert(converter = ItensComboConverter.class)
    @Column(name = "itens_json", columnDefinition = "text")
    @lombok.Builder.Default
    private List<ItemCombo> itens = new ArrayList<>();

    public List<Integer> dias() {
        return diasSemana == null || diasSemana.isBlank() ? List.of()
                : java.util.Arrays.stream(diasSemana.split(",")).map(Integer::valueOf).toList();
    }

    /** Ativa no instante informado (fuso da loja). Janela que vira a noite conta no dia em que começou. */
    public boolean vigente(LocalDateTime agora) {
        if (situacao != Situacao.ATIVO) {
            return false;
        }
        LocalTime hora = agora.toLocalTime();
        LocalDate dia = agora.toLocalDate();
        if (horaInicio != null && horaFim != null) {
            if (horaFim.isAfter(horaInicio)) {
                if (hora.isBefore(horaInicio) || !hora.isBefore(horaFim)) {
                    return false;
                }
            } else if (hora.isBefore(horaFim)) {
                dia = dia.minusDays(1);
            } else if (hora.isBefore(horaInicio)) {
                return false;
            }
        }
        return (dataInicio == null || !dia.isBefore(dataInicio)) && (dataFim == null || !dia.isAfter(dataFim))
                && (dias().isEmpty() || dias().contains(dia.getDayOfWeek().getValue()));
    }
}
