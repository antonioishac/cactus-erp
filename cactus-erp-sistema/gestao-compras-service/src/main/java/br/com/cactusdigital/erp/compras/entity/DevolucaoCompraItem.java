package br.com.cactusdigital.erp.compras.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.*;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.Filter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME, condition = "(:empresaId = 0 or exists (select 1 from devolucao_compra d where d.id = devolucao_id "
        + "and d.empresa_id = :empresaId))")
@Entity
@Table(name = "devolucao_compra_item")
public class DevolucaoCompraItem extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "devolucao_id", nullable = false)
    private DevolucaoCompra devolucao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_compra_item_id", nullable = false)
    private PedidoCompraItem pedidoCompraItem;

    @Column(name = "quantidade", nullable = false, precision = 18, scale = 6)
    private BigDecimal quantidade;

    @Column(name = "deposito_id", nullable = false)
    private Long depositoId;

    @Column(name = "lote_id")
    private Long loteId;

    @Column(name = "valor", nullable = false, precision = 18, scale = 6)
    private BigDecimal valor;
}
