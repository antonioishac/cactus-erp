package br.com.cactusdigital.erp.fiscal.repository;

import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalPeriodoItemResponse;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotaFiscalConsumidorRepository extends JpaRepository<NotaFiscalConsumidor, Long> {

    boolean existsByPedidoId(Long pedidoId);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 na coleção {@code itens} — ver {@code PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT n FROM NotaFiscalConsumidor n LEFT JOIN FETCH n.itens WHERE n.id IN :ids")
    List<NotaFiscalConsumidor> buscarComItens(@Param("ids") List<Long> ids);

    /** Projeção plana pro relatório unificado "notas emitidas por período" — ver Javadoc
     * de {@code NotaFiscalEletronicaRepository#buscarParaRelatorio}. */
    @Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.NotaFiscalPeriodoItemResponse(
                'NFCE', CAST(n.numero AS string), n.serie, n.dataEmissao, n.situacao, n.valorTotal)
            FROM NotaFiscalConsumidor n
            WHERE n.dataEmissao >= :inicio AND n.dataEmissao < :fim
            AND (:empresaId IS NULL OR n.empresaId = :empresaId)
            """)
    List<NotaFiscalPeriodoItemResponse> buscarParaRelatorio(
            @Param("inicio") Instant inicio, @Param("fim") Instant fim, @Param("empresaId") Long empresaId);

    /** Trava o documento antes de transmitir, para não enviar o mesmo duas vezes à SEFAZ. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM NotaFiscalConsumidor e WHERE e.id = :id")
    Optional<NotaFiscalConsumidor> buscarParaAtualizar(@Param("id") Long id);

    @org.springframework.data.jpa.repository.Query("""
            SELECT n FROM NotaFiscalConsumidor n
            WHERE n.empresaId = :empresaId AND n.dataEmissao >= :inicio AND n.dataEmissao < :fim
            ORDER BY n.serie, n.numero
            """)
    java.util.List<br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor> buscarDoContador(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("inicio") java.time.Instant inicio,
            @org.springframework.data.repository.query.Param("fim") java.time.Instant fim);

    @org.springframework.data.jpa.repository.Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.NumeroUsado(n.modelo, n.serie, n.numero, n.situacao, n.id)
            FROM NotaFiscalConsumidor n WHERE n.empresaId = :empresaId
            """)
    java.util.List<br.com.cactusdigital.erp.fiscal.dto.NumeroUsado> numerosUsados(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId);

    @org.springframework.data.jpa.repository.Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.ResumoCfopItem(n.modelo, COALESCE(i.cstIcms, i.csosn),
                   SUM(i.valorTotal), SUM(i.valorBaseIcms), SUM(i.valorIcms), SUM(i.valorIbs), SUM(i.valorCbs))
            FROM NotaFiscalConsumidor n JOIN n.itens i
            WHERE n.empresaId = :empresaId AND n.dataEmissao >= :inicio AND n.dataEmissao < :fim
              AND n.situacao = br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.AUTORIZADA
            GROUP BY n.modelo, COALESCE(i.cstIcms, i.csosn)
            ORDER BY COALESCE(i.cstIcms, i.csosn)
            """)
    java.util.List<br.com.cactusdigital.erp.fiscal.dto.ResumoCfopItem> resumirPorCst(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("inicio") java.time.Instant inicio,
            @org.springframework.data.repository.query.Param("fim") java.time.Instant fim);
}
