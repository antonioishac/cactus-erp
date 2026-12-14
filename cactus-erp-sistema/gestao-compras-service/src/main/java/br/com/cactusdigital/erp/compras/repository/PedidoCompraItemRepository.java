package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.dto.ProdutoEmPedidoResponse;
import br.com.cactusdigital.erp.compras.entity.PedidoCompraItem;
import br.com.cactusdigital.erp.compras.entity.SituacaoPedidoCompra;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PedidoCompraItemRepository extends JpaRepository<PedidoCompraItem, Long> {

    @Query("""
            SELECT new br.com.cactusdigital.erp.compras.dto.ProdutoEmPedidoResponse(
                i.produtoId, SUM((i.quantidade - i.quantidadeRecebida) * i.fatorConversaoEstoque), MIN(i.pedido.dataPrevistaEntrega))
            FROM PedidoCompraItem i
            WHERE i.pedido.empresaId = :empresaId AND i.pedido.situacao IN :situacoes AND i.quantidade > i.quantidadeRecebida
            GROUP BY i.produtoId
            """)
    List<ProdutoEmPedidoResponse> pendentesPorProduto(
            @Param("empresaId") Long empresaId, @Param("situacoes") List<SituacaoPedidoCompra> situacoes);

}
