package br.com.cactusdigital.erp.estoque.repository;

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

    Page<EstoqueMovimento> findByProdutoIdAndDepositoId(Long produtoId, Long depositoId, Pageable pageable);

    Page<EstoqueMovimento> findByProdutoId(Long produtoId, Pageable pageable);

    Page<EstoqueMovimento> findByDepositoId(Long depositoId, Pageable pageable);

    /** Base pra curva ABC: todas as saídas do período, pra agregar valor movimentado por produto (sem paginação de propósito). */
    List<EstoqueMovimento> findByTipoMovimentoAndDataMovimentoBetween(TipoMovimentoEstoque tipoMovimento, Instant inicio, Instant fim);

    /** Base pra ficha de movimentação (relatório) — ledger cronológico de um produto no
     * período, limite superior exclusivo (mesmo critério já usado no {@code fiscal-service}
     * pros exports SPED: {@code dataInicio.atStartOfDay}/{@code dataFim.plusDays(1).atStartOfDay},
     * evita incluir o instante exato da meia-noite do dia seguinte). */
    List<EstoqueMovimento> findByProdutoIdAndDataMovimentoGreaterThanEqualAndDataMovimentoLessThanOrderByDataMovimentoAsc(
            Long produtoId, Instant inicio, Instant fimExclusivo);

    java.util.Optional<br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento> findFirstByOrigemTipoAndOrigemId(
            br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque origemTipo, Long origemId);
}
