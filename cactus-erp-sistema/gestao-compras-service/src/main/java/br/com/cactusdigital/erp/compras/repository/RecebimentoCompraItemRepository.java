package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.entity.RecebimentoCompraItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecebimentoCompraItemRepository extends JpaRepository<RecebimentoCompraItem, Long> {

    /** Uma linha por produto e pedido: {@code [produtoId, dataPedido, primeiroRecebimento]}. Só entrega única. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT i.pedidoCompraItem.produtoId, i.recebimento.pedido.dataPedido, MIN(i.recebimento.dataRecebimento)
            FROM RecebimentoCompraItem i
            WHERE i.recebimento.pedido.empresaId = :empresaId
              AND i.recebimento.pedido.tipo = br.com.cactusdigital.erp.compras.entity.TipoPedidoCompra.NORMAL
              AND i.recebimento.pedido.dataPedido >= :desde
            GROUP BY i.pedidoCompraItem.produtoId, i.recebimento.pedido.id, i.recebimento.pedido.dataPedido
            """)
    java.util.List<Object[]> entregas(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("desde") java.time.LocalDate desde);
}
