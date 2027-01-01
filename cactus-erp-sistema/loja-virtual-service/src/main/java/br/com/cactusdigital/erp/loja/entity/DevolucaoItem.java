package br.com.cactusdigital.erp.loja.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/** Quanto de um item do pedido está sendo devolvido. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Entity
@Table(name = "devolucao_item")
public class DevolucaoItem extends BaseEntity {

    @Column(name = "devolucao_id", nullable = false)
    private Long devolucaoId;

    @Column(name = "item_pedido_id", nullable = false)
    private Long itemPedidoId;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    /** Variante que vai no lugar (troca); nulo na devolução comum. */
    @Column(name = "variante_troca_id")
    private Long varianteTrocaId;
}
