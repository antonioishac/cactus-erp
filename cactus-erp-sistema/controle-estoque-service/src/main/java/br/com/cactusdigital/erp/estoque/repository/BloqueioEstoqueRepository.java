package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.BloqueioEstoque;
import br.com.cactusdigital.erp.estoque.entity.SituacaoBloqueio;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface BloqueioEstoqueRepository extends JpaRepository<BloqueioEstoque, Long> {

    @Query("""
            SELECT b FROM BloqueioEstoque b
            WHERE (:produtoId IS NULL OR b.produtoId = :produtoId)
            AND (:depositoId IS NULL OR b.depositoId = :depositoId)
            AND (:situacao IS NULL OR b.situacao = :situacao)
            """)
    Page<BloqueioEstoque> buscar(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId,
            @Param("situacao") SituacaoBloqueio situacao, Pageable pageable);

    /** Só a chave, sem carregar a entidade: o saldo precisa ser travado antes do bloqueio. */
    @Query("SELECT b.produtoId, b.depositoId FROM BloqueioEstoque b WHERE b.id = :id")
    List<Object[]> chave(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BloqueioEstoque b WHERE b.id = :id")
    Optional<BloqueioEstoque> travar(@Param("id") Long id);
}
