package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisicoItem;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoqueLote;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Consultas da central de relatórios — sempre restritas à empresa do usuário. */
public interface CentralRelatorioRepository extends Repository<EstoqueMovimento, Long> {

    @Query("""
            SELECT s FROM SaldoEstoque s JOIN FETCH s.deposito d
            WHERE d.empresaId = :empresaId
            AND (:depositoId IS NULL OR d.id = :depositoId)
            AND (:produtoId IS NULL OR s.produtoId = :produtoId)
            """)
    List<SaldoEstoque> saldos(@Param("empresaId") Long empresaId, @Param("depositoId") Long depositoId,
            @Param("produtoId") Long produtoId);

    @Query("""
            SELECT m FROM EstoqueMovimento m JOIN FETCH m.deposito d LEFT JOIN FETCH m.lote
            WHERE d.empresaId = :empresaId
            AND m.tipoMovimento IN :tipos
            AND m.dataMovimento >= :inicio AND m.dataMovimento < :fim
            AND (:depositoId IS NULL OR d.id = :depositoId)
            AND (:produtoId IS NULL OR m.produtoId = :produtoId)
            ORDER BY m.dataMovimento, m.id
            """)
    List<EstoqueMovimento> movimentos(@Param("empresaId") Long empresaId,
            @Param("tipos") Collection<TipoMovimentoEstoque> tipos, @Param("inicio") Instant inicio,
            @Param("fim") Instant fim, @Param("depositoId") Long depositoId, @Param("produtoId") Long produtoId);

    @Query("""
            SELECT i FROM InventarioFisicoItem i JOIN FETCH i.inventario v JOIN FETCH v.deposito d
            LEFT JOIN FETCH i.lote
            WHERE v.empresaId = :empresaId
            AND v.dataAbertura >= :inicio AND v.dataAbertura < :fim
            AND (:depositoId IS NULL OR d.id = :depositoId)
            AND (:produtoId IS NULL OR i.produtoId = :produtoId)
            ORDER BY v.dataAbertura, v.id, i.id
            """)
    List<InventarioFisicoItem> itensInventario(@Param("empresaId") Long empresaId, @Param("inicio") Instant inicio,
            @Param("fim") Instant fim, @Param("depositoId") Long depositoId, @Param("produtoId") Long produtoId);

    @Query("""
            SELECT s FROM SaldoEstoqueLote s JOIN FETCH s.deposito d JOIN FETCH s.lote
            WHERE d.empresaId = :empresaId AND s.quantidade <> 0
            AND (:depositoId IS NULL OR d.id = :depositoId)
            AND (:produtoId IS NULL OR s.produtoId = :produtoId)
            """)
    List<SaldoEstoqueLote> saldosLote(@Param("empresaId") Long empresaId, @Param("depositoId") Long depositoId,
            @Param("produtoId") Long produtoId);
}
