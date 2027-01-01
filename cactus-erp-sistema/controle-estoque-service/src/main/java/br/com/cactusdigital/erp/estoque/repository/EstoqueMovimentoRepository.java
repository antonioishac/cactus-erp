package br.com.cactusdigital.erp.estoque.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EstoqueMovimentoRepository extends JpaRepository<EstoqueMovimento, Long> {

    java.util.List<EstoqueMovimento> findByProdutoIdAndOrigemTipoInAndOrigemIdAndLoteIsNotNull(
            Long produtoId, java.util.Collection<br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque> origens, Long origemId);

    @org.springframework.data.jpa.repository.Query("""
            SELECT m FROM EstoqueMovimento m
            WHERE (:produtoId IS NULL OR m.produtoId = :produtoId)
            AND (:depositoId IS NULL OR m.deposito.id = :depositoId)
            AND (:empresaId IS NULL OR m.deposito.empresaId = :empresaId)
            """)
    Page<EstoqueMovimento> filtrar(@org.springframework.data.repository.query.Param("produtoId") Long produtoId,
            @org.springframework.data.repository.query.Param("depositoId") Long depositoId,
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId, Pageable pageable);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "deposito")
    List<EstoqueMovimento> findByLoteIdOrderByDataMovimentoAscIdAsc(Long loteId);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"deposito", "lote"})
    List<EstoqueMovimento> findByOrigemTipoInAndObservacaoIn(
            java.util.Collection<br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque> origens,
            java.util.Collection<String> observacoes);

    Page<EstoqueMovimento> findByProdutoIdAndDepositoId(Long produtoId, Long depositoId, Pageable pageable);

    Page<EstoqueMovimento> findByProdutoId(Long produtoId, Pageable pageable);

    Page<EstoqueMovimento> findByDepositoId(Long depositoId, Pageable pageable);

    /** Base pra curva ABC: valor movimentado por produto no período, somado no banco. Cada linha: {@code [produtoId, valor]}. */
    @Query("""
            SELECT m.produtoId, SUM(m.quantidade * COALESCE(m.custoUnitario, 0)) FROM EstoqueMovimento m
            WHERE m.tipoMovimento = :tipo AND m.dataMovimento BETWEEN :inicio AND :fim
            AND (:depositoId IS NULL OR m.deposito.id = :depositoId)
            AND (:empresaId IS NULL OR m.deposito.empresaId = :empresaId)
            GROUP BY m.produtoId
            """)
    List<Object[]> valorPorProduto(@Param("tipo") TipoMovimentoEstoque tipo, @Param("inicio") Instant inicio,
            @Param("fim") Instant fim, @Param("depositoId") Long depositoId, @Param("empresaId") Long empresaId);

    /** Base pra ficha de movimentação (relatório) — ledger cronológico de um produto no
     * período, limite superior exclusivo (mesmo critério já usado no {@code fiscal-service}
     * pros exports SPED: {@code dataInicio.atStartOfDay}/{@code dataFim.plusDays(1).atStartOfDay},
     * evita incluir o instante exato da meia-noite do dia seguinte). */
    List<EstoqueMovimento> findByProdutoIdAndDataMovimentoGreaterThanEqualAndDataMovimentoLessThanOrderByDataMovimentoAsc(
            Long produtoId, Instant inicio, Instant fimExclusivo);

    java.util.Optional<br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento> findFirstByOrigemTipoAndOrigemId(
            br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque origemTipo, Long origemId);

    /**
     * Quanto o saldo variou depois de {@code desde}. {@code loteId} restringe ao lote; {@code semLote} ao que não tem
     * lote; sem nenhum dos dois, o produto todo.
     */
    @Query("""
            SELECT COALESCE(SUM(m.quantidadeNova - m.quantidadeAnterior), 0) FROM EstoqueMovimento m LEFT JOIN m.lote l
            WHERE m.produtoId = :produtoId AND m.deposito.id = :depositoId AND m.dataMovimento > :desde
            AND (:loteId IS NULL OR l.id = :loteId)
            AND (:semLote = false OR l.id IS NULL)
            """)
    java.math.BigDecimal variacaoDesde(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId,
            @Param("loteId") Long loteId, @Param("semLote") boolean semLote, @Param("desde") Instant desde);

    /** Pares (produtoId, lançamentos de perda ou ajuste manual): o que saiu do fluxo normal. */
    @Query("""
            SELECT m.produtoId, COUNT(m) FROM EstoqueMovimento m
            WHERE m.deposito.id = :depositoId AND m.dataMovimento >= :desde
            AND (m.tipoMovimento = br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque.PERDA
                 OR m.origemTipo = br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque.AJUSTE_MANUAL)
            GROUP BY m.produtoId
            """)
    List<Object[]> ajustesEPerdasDesde(@Param("depositoId") Long depositoId, @Param("desde") Instant desde);

    /** 0 quando a chave já existe (o efeito já foi aplicado); o concorrente espera o commit do outro. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            value = "INSERT IGNORE INTO movimento_idempotencia (chave) VALUES (:chave)", nativeQuery = true)
    int registrarChave(@org.springframework.data.repository.query.Param("chave") String chave);

    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query(
            value = "DELETE FROM movimento_idempotencia WHERE chave = :chave", nativeQuery = true)
    int apagarChave(@org.springframework.data.repository.query.Param("chave") String chave);
}
