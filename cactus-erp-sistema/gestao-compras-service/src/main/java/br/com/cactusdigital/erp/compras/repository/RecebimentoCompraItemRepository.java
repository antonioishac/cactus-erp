package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.entity.RecebimentoCompraItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecebimentoCompraItemRepository extends JpaRepository<RecebimentoCompraItem, Long> {

    /** Itens de pedidos normais já enviados ao fornecedor, para avaliar as entregas. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT i FROM PedidoCompraItem i JOIN FETCH i.pedido p
            WHERE p.empresaId = :empresaId AND p.dataPedido >= :desde
              AND p.tipo = br.com.cactusdigital.erp.compras.entity.TipoPedidoCompra.NORMAL
              AND p.situacao IN (br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra.ENVIADO,
                  br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra.PARCIALMENTE_RECEBIDO,
                  br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra.RECEBIDO_TOTAL)
            """)
    java.util.List<br.com.cactusdigital.erp.compras.entity.PedidoCompraItem> itensPedidos(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("desde") java.time.LocalDate desde);

    /** {@code [pedidoId, último recebimento]}. */
    @org.springframework.data.jpa.repository.Query("""
            SELECT r.pedido.id, MAX(r.dataRecebimento) FROM RecebimentoCompra r
            WHERE r.pedido.empresaId = :empresaId AND r.pedido.dataPedido >= :desde
            GROUP BY r.pedido.id
            """)
    java.util.List<Object[]> ultimasEntregas(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("desde") java.time.LocalDate desde);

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
