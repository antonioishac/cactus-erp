package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Quantidade de um produto/depósito comprometida por uma origem (venda, ordem de produção...). */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "reserva_estoque")
public class ReservaEstoque extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "origem_tipo", nullable = false, length = 25)
    private OrigemReserva origemTipo;

    @Column(name = "origem_id", nullable = false)
    private Long origemId;

    @Column(name = "produto_id", nullable = false)
    private Long produtoId;

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade = BigDecimal.ZERO;

    @Column(name = "quantidade_consumida", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidadeConsumida = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 15)
    private SituacaoReserva situacao = SituacaoReserva.ATIVA;

    @Column(name = "expira_em")
    private Instant expiraEm;

    /** O que ainda pesa no saldo reservado. */
    public BigDecimal getQuantidadePendente() {
        return situacao == SituacaoReserva.ATIVA ? quantidade.subtract(quantidadeConsumida) : BigDecimal.ZERO;
    }
}
