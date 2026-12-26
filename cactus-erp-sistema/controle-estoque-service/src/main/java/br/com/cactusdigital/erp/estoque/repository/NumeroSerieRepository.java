package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.NumeroSerie;
import br.com.cactusdigital.erp.estoque.entity.SituacaoNumeroSerie;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NumeroSerieRepository extends JpaRepository<NumeroSerie, Long> {

    @org.springframework.data.jpa.repository.Query("""
            SELECT n FROM NumeroSerie n LEFT JOIN n.deposito d
            WHERE n.produtoId = :produtoId AND (:empresaId IS NULL OR d IS NULL OR d.empresaId = :empresaId)
            """)
    Page<NumeroSerie> filtrar(@org.springframework.data.repository.query.Param("produtoId") Long produtoId,
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId, Pageable pageable);

    Page<NumeroSerie> findByDepositoIdAndSituacao(Long depositoId, SituacaoNumeroSerie situacao, Pageable pageable);

    Optional<NumeroSerie> findByProdutoIdAndNumeroSerie(Long produtoId, String numeroSerie);
}
