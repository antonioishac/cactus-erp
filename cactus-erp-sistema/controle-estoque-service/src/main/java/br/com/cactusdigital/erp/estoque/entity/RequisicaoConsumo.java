package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;

/** Retirada para uso próprio, apropriada a um centro de custo. A empresa é a do depósito. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "requisicao_consumo")
public class RequisicaoConsumo extends BaseEntity {

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "centro_custo_id", nullable = false)
    private Long centroCustoId;

    @Column(name = "centro_custo_nome", nullable = false, length = 150)
    private String centroCustoNome;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoRequisicaoConsumo situacao = SituacaoRequisicaoConsumo.SOLICITADA;

    @Column(name = "observacao", length = 200)
    private String observacao;

    @Column(name = "custo_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoTotal = BigDecimal.ZERO;

    @Column(name = "data_atendimento")
    private Instant dataAtendimento;

    @ElementCollection
    @CollectionTable(name = "requisicao_consumo_item", joinColumns = @JoinColumn(name = "requisicao_id"))
    @OrderColumn(name = "sequencia")
    @BatchSize(size = 100)
    private List<RequisicaoConsumoItem> itens = new ArrayList<>();
}
