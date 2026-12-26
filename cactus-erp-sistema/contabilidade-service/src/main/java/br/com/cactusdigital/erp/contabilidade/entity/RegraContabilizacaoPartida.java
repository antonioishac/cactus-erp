package br.com.cactusdigital.erp.contabilidade.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Partida de uma {@link RegraContabilizacao}: {@link #percentual} de {@link #baseValor} vai para
 * {@link #conta} (a débito ou a crédito), opcionalmente com {@link #centroCusto} (rateio por centro de custo).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from regra_contabilizacao p where p.id = "
        + "regra_contabilizacao_id and (p.empresa_id is null or p.empresa_id = :empresaId)))")
@Entity
@Table(name = "regra_contabilizacao_partida")
public class RegraContabilizacaoPartida extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "regra_contabilizacao_id", nullable = false)
    private RegraContabilizacao regra;

    @Column(name = "ordem", nullable = false)
    private int ordem;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_partida", nullable = false, length = 10)
    private TipoPartida tipoPartida;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conta_id", nullable = false)
    private PlanoConta conta;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "centro_custo_id")
    private CentroCusto centroCusto;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "base_valor", nullable = false, length = 15)
    private BaseValorPartida baseValor = BaseValorPartida.TOTAL;

    @Builder.Default
    @Column(name = "percentual", nullable = false, precision = 9, scale = 6)
    private BigDecimal percentual = new BigDecimal("100");
}
