package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.TransformacaoEstoque;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransformacaoEstoqueRepository extends JpaRepository<TransformacaoEstoque, Long> {

    @Query("""
            SELECT t FROM TransformacaoEstoque t
            WHERE (:empresaId IS NULL OR t.depositoId IN (SELECT d.id FROM Deposito d WHERE d.empresaId = :empresaId))
            """)
    Page<TransformacaoEstoque> buscar(@Param("empresaId") Long empresaId, Pageable pageable);
}
