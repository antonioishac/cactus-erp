package br.com.cactusdigital.erp.contabilidade.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.Situacao;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.BatchSize;

/**
 * Regra de contabilização: para o {@link #evento} da empresa, debita {@link #contaDebito} e
 * credita {@link #contaCredito} pelo valor do evento (opcionalmente com {@link #centroCusto}
 * nas duas partidas). Uma regra por (empresa, evento). Com {@link #partidas} preenchidas, elas
 * substituem o par débito/crédito (múltiplas partidas e rateio por percentual/componente do valor).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "regra_contabilizacao")
public class RegraContabilizacao extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Enumerated(EnumType.STRING)
    @Column(name = "evento", nullable = false, length = 40)
    private EventoContabil evento;

    @Column(name = "descricao", length = 150)
    private String descricao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conta_debito_id")
    private PlanoConta contaDebito;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conta_credito_id")
    private PlanoConta contaCredito;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "centro_custo_id")
    private CentroCusto centroCusto;

    /** Placeholders aceitos: {evento}, {origemId}, {documento}. */
    @Column(name = "historico_modelo", nullable = false, length = 250)
    private String historicoModelo;

    /** Partidas com rateio; vazio = modo simples (par {@link #contaDebito}/{@link #contaCredito}). */
    @Builder.Default
    @OneToMany(mappedBy = "regra", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("ordem ASC, id ASC")
    @BatchSize(size = 50)
    private List<RegraContabilizacaoPartida> partidas = new ArrayList<>();

    @Builder.Default
    @Column(name = "situacao", nullable = false, length = 1)
    private Situacao situacao = Situacao.ATIVO;
}
