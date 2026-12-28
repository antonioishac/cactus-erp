package br.com.cactusdigital.erp.contabilidade.repository;

import br.com.cactusdigital.erp.contabilidade.entity.Orcamento;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrcamentoRepository extends JpaRepository<Orcamento, Long> {

    @Query("""
            SELECT o FROM Orcamento o
            WHERE o.empresaId = :empresaId AND o.competencia BETWEEN :inicio AND :fim
              AND (:centroCustoId IS NULL OR o.centroCustoId = :centroCustoId)
            """)
    List<Orcamento> buscar(@Param("empresaId") Long empresaId, @Param("inicio") LocalDate inicio,
            @Param("fim") LocalDate fim, @Param("centroCustoId") Long centroCustoId);

    @Query("""
            SELECT o FROM Orcamento o
            WHERE o.empresaId = :empresaId AND o.competencia = :competencia AND o.contaId = :contaId
              AND COALESCE(o.centroCustoId, 0) = COALESCE(:centroCustoId, 0)
            """)
    Optional<Orcamento> localizar(@Param("empresaId") Long empresaId, @Param("competencia") LocalDate competencia,
            @Param("contaId") Long contaId, @Param("centroCustoId") Long centroCustoId);
}
