package br.com.cactusdigital.erp.fiscal.repository;

import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalPeriodoItemResponse;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotaFiscalEletronicaRepository extends JpaRepository<NotaFiscalEletronica, Long> {

    /** Existe NF-e da venda em situação que impede uma nova (qualquer uma fora de {@code situacoesLiberadas}). */
    boolean existsByVendaIdAndSituacaoNotIn(Long vendaId, Collection<SituacaoNotaFiscal> situacoesLiberadas);

    /** NF-e AUTORIZADA da venda (a "nova emissão após cancelamento" deixa no máximo uma ativa). */
    java.util.Optional<NotaFiscalEletronica> findFirstByVendaIdAndSituacao(Long vendaId, SituacaoNotaFiscal situacao);

    /** Alguma NF-e do ERP (em qualquer situação) usa um número da faixa? Usa o índice empresa/série/número. */
    boolean existsByEmpresaIdAndSerieAndNumeroBetween(Long empresaId, String serie, Long numeroInicial, Long numeroFinal);

    @Query("""
            SELECT n FROM NotaFiscalEletronica n
            WHERE (:situacao IS NULL OR n.situacao = :situacao) AND (:empresaId IS NULL OR n.empresaId = :empresaId)
            """)
    org.springframework.data.domain.Page<NotaFiscalEletronica> filtrar(@Param("situacao") SituacaoNotaFiscal situacao,
            @Param("empresaId") Long empresaId, org.springframework.data.domain.Pageable pageable);

    /** {@code LEFT JOIN FETCH} pra evitar N+1 na coleção {@code itens} — ver
     * {@link br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport}. */
    @Query("SELECT DISTINCT n FROM NotaFiscalEletronica n LEFT JOIN FETCH n.itens WHERE n.id IN :ids")
    List<NotaFiscalEletronica> buscarComItens(@Param("ids") List<Long> ids);

    /** Usado pelo export SPED Fiscal (EFD ICMS/IPI e EFD Contribuições, Fase 15) — só notas
     * {@code AUTORIZADA} entram no arquivo digital, nunca {@code RASCUNHO}/{@code ENVIADA}. */
    @Query("""
            SELECT DISTINCT n FROM NotaFiscalEletronica n
            LEFT JOIN FETCH n.itens
            WHERE n.empresaId = :empresaId
              AND n.situacao = br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.AUTORIZADA
              AND n.dataEmissao >= :inicio AND n.dataEmissao < :fim
            ORDER BY n.dataEmissao ASC
            """)
    List<NotaFiscalEletronica> buscarAutorizadasNoPeriodoComItens(
            @Param("empresaId") Long empresaId, @Param("inicio") Instant inicio, @Param("fim") Instant fim);

    /**
     * Projeção plana pro relatório unificado "notas emitidas por período" (todas as
     * situações, não só {@code AUTORIZADA} — diferente de {@link #buscarAutorizadasNoPeriodoComItens},
     * que serve ao SPED) — {@code SELECT new} evita tocar a coleção {@code itens} por
     * completo, sem precisar de {@code JOIN FETCH} nem risco de N+1: o relatório é um
     * resumo, não o detalhamento item a item.
     */
    @Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.NotaFiscalPeriodoItemResponse(
                'NFE', CAST(n.numero AS string), n.serie, n.dataEmissao, n.situacao, n.valorTotal)
            FROM NotaFiscalEletronica n
            WHERE n.dataEmissao >= :inicio AND n.dataEmissao < :fim
            AND (:empresaId IS NULL OR n.empresaId = :empresaId)
            """)
    List<NotaFiscalPeriodoItemResponse> buscarParaRelatorio(
            @Param("inicio") Instant inicio, @Param("fim") Instant fim, @Param("empresaId") Long empresaId);

    /** Trava o documento antes de transmitir, para não enviar o mesmo duas vezes à SEFAZ. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM NotaFiscalEletronica e WHERE e.id = :id")
    Optional<NotaFiscalEletronica> buscarParaAtualizar(@Param("id") Long id);
}
