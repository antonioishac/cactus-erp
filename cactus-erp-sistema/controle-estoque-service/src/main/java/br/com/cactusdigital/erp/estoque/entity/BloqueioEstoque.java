package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Saldo físico que não pode ser vendido pela retaguarda (bloqueio, quarentena ou avaria). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "bloqueio_estoque")
public class BloqueioEstoque extends BaseEntity {

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    /** Lote que está retido; o descarte baixa dele e o FEFO não o consome. */
    @Column(name = "lote_id")
    private Long loteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "motivo", nullable = false, length = 15)
    private MotivoBloqueio motivo;

    @Column(name = "observacao", length = 200)
    private String observacao;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "quantidade_liberada", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeLiberada = BigDecimal.ZERO;

    @Column(name = "quantidade_descartada", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeDescartada = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoBloqueio situacao = SituacaoBloqueio.ATIVO;

    public BigDecimal getQuantidadePendente() {
        return quantidade.subtract(quantidadeLiberada).subtract(quantidadeDescartada);
    }
}
