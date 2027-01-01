package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.InventarioFisicoItem;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventarioFisicoItemRepository extends JpaRepository<InventarioFisicoItem, Long> {

    List<InventarioFisicoItem> findByInventarioId(Long inventarioId);

    /** Com item por lote, a linha sem lote do mesmo produto é só o resto (o que não está em lote nenhum). */
    boolean existsByInventarioIdAndProdutoIdAndLoteIsNotNull(Long inventarioId, Long produtoId);

    @Query("""
            SELECT DISTINCT i.produtoId FROM InventarioFisicoItem i
            WHERE i.inventario.deposito.id = :depositoId
            AND i.inventario.situacao = br.com.cactusdigital.erp.estoque.entity.SituacaoInventario.FINALIZADO
            AND i.inventario.dataFechamento >= :desde
            """)
    Set<Long> produtosContadosDesde(@Param("depositoId") Long depositoId, @Param("desde") Instant desde);

    /** Pares (produtoId, inventários finalizados em que a contagem divergiu do sistema). */
    @Query("""
            SELECT i.produtoId, COUNT(DISTINCT i.inventario.id) FROM InventarioFisicoItem i
            WHERE i.inventario.deposito.id = :depositoId
            AND i.inventario.situacao = br.com.cactusdigital.erp.estoque.entity.SituacaoInventario.FINALIZADO
            AND i.inventario.dataFechamento >= :desde
            AND i.quantidadeContada <> i.quantidadeSistema
            GROUP BY i.produtoId
            """)
    List<Object[]> divergenciasDesde(@Param("depositoId") Long depositoId, @Param("desde") Instant desde);
}
