package br.com.cactusdigital.erp.bi.repository;

import br.com.cactusdigital.erp.bi.dto.AgregadoDimensao;
import br.com.cactusdigital.erp.bi.entity.DimensaoFaturamento;
import br.com.cactusdigital.erp.bi.entity.FaturamentoDimensaoDiario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FaturamentoDimensaoDiarioRepository extends JpaRepository<FaturamentoDimensaoDiario, Long> {

    /** Ranking paginado, maior valor primeiro (ordem fixa na query — o Pageable só pagina).
     * Parâmetros nulos = sem filtro. */
    @Query(value = """
            SELECT new br.com.cactusdigital.erp.bi.dto.AgregadoDimensao(
                f.chave, MAX(f.nome), SUM(f.quantidadeVendas), SUM(f.quantidadeItens), SUM(f.valor),
                SUM(f.custo), SUM(f.valorCusteado))
            FROM FaturamentoDimensaoDiario f
            WHERE f.dimensao = :dimensao AND f.dataReferencia BETWEEN :inicio AND :fim
              AND (:empresaId IS NULL OR f.empresaId = :empresaId)
              AND (:canal IS NULL OR f.canal = :canal)
            GROUP BY f.chave
            ORDER BY SUM(f.valor) DESC, f.chave
            """,
            countQuery = """
            SELECT COUNT(DISTINCT f.chave) FROM FaturamentoDimensaoDiario f
            WHERE f.dimensao = :dimensao AND f.dataReferencia BETWEEN :inicio AND :fim
              AND (:empresaId IS NULL OR f.empresaId = :empresaId)
              AND (:canal IS NULL OR f.canal = :canal)
            """)
    Page<AgregadoDimensao> ranking(@Param("dimensao") DimensaoFaturamento dimensao, @Param("inicio") LocalDate inicio,
                                   @Param("fim") LocalDate fim, @Param("empresaId") Long empresaId,
                                   @Param("canal") String canal, Pageable pageable);

    /** Mesmo agregado, restrito às chaves informadas (período anterior das linhas da página). */
    @Query("""
            SELECT new br.com.cactusdigital.erp.bi.dto.AgregadoDimensao(
                f.chave, MAX(f.nome), SUM(f.quantidadeVendas), SUM(f.quantidadeItens), SUM(f.valor),
                SUM(f.custo), SUM(f.valorCusteado))
            FROM FaturamentoDimensaoDiario f
            WHERE f.dimensao = :dimensao AND f.dataReferencia BETWEEN :inicio AND :fim
              AND f.chave IN :chaves
              AND (:empresaId IS NULL OR f.empresaId = :empresaId)
              AND (:canal IS NULL OR f.canal = :canal)
            GROUP BY f.chave
            """)
    List<AgregadoDimensao> porChaves(@Param("dimensao") DimensaoFaturamento dimensao, @Param("inicio") LocalDate inicio,
                                     @Param("fim") LocalDate fim, @Param("empresaId") Long empresaId,
                                     @Param("canal") String canal, @Param("chaves") Collection<String> chaves);

    @Query("""
            SELECT COALESCE(SUM(f.valor), 0) FROM FaturamentoDimensaoDiario f
            WHERE f.dimensao = :dimensao AND f.dataReferencia BETWEEN :inicio AND :fim
              AND (:empresaId IS NULL OR f.empresaId = :empresaId)
              AND (:canal IS NULL OR f.canal = :canal)
            """)
    BigDecimal total(@Param("dimensao") DimensaoFaturamento dimensao, @Param("inicio") LocalDate inicio,
                     @Param("fim") LocalDate fim, @Param("empresaId") Long empresaId, @Param("canal") String canal);

    /** Por dia, do eixo produto: {@code [data, valor, valorCusteado, custo]}. */
    @Query("""
            SELECT f.dataReferencia, SUM(f.valor), SUM(f.valorCusteado), SUM(f.custo)
            FROM FaturamentoDimensaoDiario f
            WHERE f.dimensao = br.com.cactusdigital.erp.bi.entity.DimensaoFaturamento.PRODUTO
              AND f.dataReferencia BETWEEN :inicio AND :fim
              AND (:empresaId IS NULL OR f.empresaId = :empresaId)
              AND (:canal IS NULL OR f.canal = :canal)
            GROUP BY f.dataReferencia
            ORDER BY f.dataReferencia
            """)
    List<Object[]> porDia(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                          @Param("empresaId") Long empresaId, @Param("canal") String canal);

    /** {@code [empresaId, valorCusteado, custo]}. Nativa de propósito, como {@code totaisPorEmpresa}. */
    @Query(nativeQuery = true, value = """
            SELECT empresa_id, SUM(valor_custeado), SUM(custo) FROM faturamento_dimensao_diario
            WHERE dimensao = 'PRODUTO' AND empresa_id IN (:ids) AND data_referencia BETWEEN :inicio AND :fim
            GROUP BY empresa_id
            """)
    List<Object[]> custoPorEmpresa(@Param("ids") Collection<Long> ids, @Param("inicio") LocalDate inicio,
                                   @Param("fim") LocalDate fim);

    /** Bulk delete — ver Javadoc de {@code EstoqueValorSnapshotRepository#deleteByDataReferencia}. */
    @Modifying
    @Query("DELETE FROM FaturamentoDimensaoDiario f WHERE f.dataReferencia BETWEEN :inicio AND :fim")
    void deleteByPeriodo(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim);
}
