package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.PontoReposicao;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PontoReposicaoRepository extends JpaRepository<PontoReposicao, Long> {

    Optional<PontoReposicao> findByProdutoIdAndDepositoId(Long produtoId, Long depositoId);

    @EntityGraph(attributePaths = "deposito")
    @Query("""
            SELECT p FROM PontoReposicao p WHERE p.deposito.empresaId = :empresaId
              AND (:depositoId IS NULL OR p.deposito.id = :depositoId)
              AND (:produtoId IS NULL OR p.produtoId = :produtoId)
            """)
    Page<PontoReposicao> filtrar(@Param("empresaId") Long empresaId, @Param("depositoId") Long depositoId,
            @Param("produtoId") Long produtoId, Pageable pageable);

    @Query("""
            SELECT p FROM PontoReposicao p JOIN FETCH p.deposito d WHERE d.empresaId = :empresaId
              AND (:depositoId IS NULL OR d.id = :depositoId)
            """)
    List<PontoReposicao> daEmpresa(@Param("empresaId") Long empresaId, @Param("depositoId") Long depositoId);

    @Query("""
            SELECT s FROM SaldoEstoque s JOIN FETCH s.deposito d WHERE d.empresaId = :empresaId
              AND (:depositoId IS NULL OR d.id = :depositoId)
            """)
    List<SaldoEstoque> saldos(@Param("empresaId") Long empresaId, @Param("depositoId") Long depositoId);
}
