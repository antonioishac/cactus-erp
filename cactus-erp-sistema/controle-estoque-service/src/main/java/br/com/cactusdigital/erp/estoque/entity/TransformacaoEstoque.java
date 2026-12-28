package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.BatchSize;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Desmontagem/fracionamento. A empresa é a do depósito. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "transformacao_estoque")
public class TransformacaoEstoque extends BaseEntity {

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "custo_total", nullable = false, precision = 18, scale = 6)
    private BigDecimal custoTotal = BigDecimal.ZERO;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "observacao", length = 200)
    private String observacao;

    @ElementCollection
    @CollectionTable(name = "transformacao_estoque_item", joinColumns = @JoinColumn(name = "transformacao_id"))
    @OrderColumn(name = "sequencia")
    @BatchSize(size = 100)
    private List<TransformacaoItem> itens = new ArrayList<>();
}
