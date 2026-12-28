package br.com.cactusdigital.erp.bi.repository;

import br.com.cactusdigital.erp.bi.entity.FaturamentoDiario;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FaturamentoDiarioRepository extends JpaRepository<FaturamentoDiario, Long> {

    /** Parâmetros nulos = sem filtro. Ordem cronológica, B2B antes de PDV no mesmo dia. */
    @Query("""
            SELECT f FROM FaturamentoDiario f
            WHERE f.dataReferencia BETWEEN :inicio AND :fim
              AND (:empresaId IS NULL OR f.empresaId = :empresaId)
              AND (:canal IS NULL OR f.canal = :canal)
            ORDER BY f.dataReferencia, f.empresaId, f.canal
            """)
    List<FaturamentoDiario> buscar(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                                   @Param("empresaId") Long empresaId, @Param("canal") String canal);

    /** {@code @Modifying} bulk delete — ver Javadoc de
     * {@code EstoqueValorSnapshotRepository#deleteByDataReferencia}. */
    @Modifying
    @Query("DELETE FROM FaturamentoDiario f WHERE f.dataReferencia BETWEEN :inicio AND :fim")
    void deleteByPeriodo(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);

    @Modifying
    @Query("DELETE FROM FaturamentoDiario f WHERE f.dataReferencia BETWEEN :inicio AND :fim AND f.canal <> :canal")
    void deleteByPeriodoExcetoCanal(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim, @Param("canal") String canal);

    /** {@code [empresaId, vendas, líquido]}. Nativa de propósito: fora do filtro de empresa (ver ComparativoFiliaisService). */
    @org.springframework.data.jpa.repository.Query(nativeQuery = true, value = """
            SELECT empresa_id, SUM(quantidade_vendas), SUM(valor_liquido) FROM faturamento_diario
            WHERE empresa_id IN (:ids) AND data_referencia BETWEEN :inicio AND :fim GROUP BY empresa_id
            """)
    java.util.List<Object[]> totaisPorEmpresa(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids,
            @org.springframework.data.repository.query.Param("inicio") java.time.LocalDate inicio,
            @org.springframework.data.repository.query.Param("fim") java.time.LocalDate fim);
}
