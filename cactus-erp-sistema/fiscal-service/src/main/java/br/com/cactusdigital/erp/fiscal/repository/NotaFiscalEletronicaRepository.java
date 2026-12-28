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
    @Query("""
            SELECT COUNT(n) > 0 FROM NotaFiscalEletronica n
            WHERE n.vendaId = :vendaId AND n.notaOrigemId IS NULL AND n.situacao NOT IN :liberadas
            """)
    boolean existsByVendaIdAndSituacaoNotIn(@Param("vendaId") Long vendaId,
            @Param("liberadas") Collection<SituacaoNotaFiscal> situacoesLiberadas);

    boolean existsByVendaIdAndNotaOrigemIdIsNotNullAndSituacaoIn(Long vendaId, Collection<SituacaoNotaFiscal> situacoes);

    /** NF-e AUTORIZADA da venda (a "nova emissão após cancelamento" deixa no máximo uma ativa). */
    default java.util.Optional<NotaFiscalEletronica> findFirstByVendaIdAndSituacao(Long vendaId, SituacaoNotaFiscal situacao) {
        return findFirstByVendaIdAndSituacaoAndNotaOrigemIdIsNull(vendaId, situacao);
    }

    java.util.Optional<NotaFiscalEletronica> findFirstByVendaIdAndSituacaoAndNotaOrigemIdIsNull(Long vendaId,
            SituacaoNotaFiscal situacao);

    /** NF-e de venda ainda vigente (ou em composição) do pedido da loja. */
    @Query("""
            SELECT COUNT(n) > 0 FROM NotaFiscalEletronica n
            WHERE n.pedidoId = :pedidoId AND n.notaOrigemId IS NULL
              AND n.situacao NOT IN (br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.CANCELADA,
                                     br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.REJEITADA)
            """)
    boolean existePedidoAtivo(@Param("pedidoId") Long pedidoId);

    /** Devoluções da NF-e que ainda consomem saldo (rascunho inclusive). */
    @Query("""
            SELECT DISTINCT n FROM NotaFiscalEletronica n LEFT JOIN FETCH n.itens
            WHERE n.notaOrigemId = :origemId
              AND n.situacao NOT IN (br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.CANCELADA,
                                     br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.DENEGADA)
            """)
    List<NotaFiscalEletronica> buscarDevolucoesAtivas(@Param("origemId") Long origemId);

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
              AND n.notaOrigemId IS NULL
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
                CASE WHEN n.notaOrigemId IS NULL THEN 'NFE' ELSE 'NFE-DEVOLUCAO' END, CAST(n.numero AS string), n.serie, n.dataEmissao, n.situacao, n.valorTotal)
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

    /** Notas emitidas ou canceladas no período (pacote do contador). */
    @Query("""
            SELECT n FROM NotaFiscalEletronica n
            WHERE n.empresaId = :empresaId
              AND ((n.dataEmissao >= :inicio AND n.dataEmissao < :fim)
                OR (n.dataCancelamento >= :inicio AND n.dataCancelamento < :fim))
            ORDER BY n.serie, n.numero
            """)
    List<NotaFiscalEletronica> buscarDoContador(@Param("empresaId") Long empresaId,
            @Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @org.springframework.data.jpa.repository.Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.NumeroUsado(n.modelo, n.serie, n.numero, n.situacao, n.id)
            FROM NotaFiscalEletronica n WHERE n.empresaId = :empresaId
            """)
    java.util.List<br.com.cactusdigital.erp.fiscal.dto.NumeroUsado> numerosUsados(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId);

    @org.springframework.data.jpa.repository.Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.ResumoCfopItem(n.modelo, i.cfop, COALESCE(i.cstIcms, i.csosn),
                   SUM(i.valorTotal), SUM(i.valorDesconto), SUM(i.valorBaseIcms), SUM(i.valorIcms), SUM(i.valorSt),
                   SUM(i.valorIpi), SUM(i.valorIbs), SUM(i.valorCbs))
            FROM NotaFiscalEletronica n JOIN n.itens i
            WHERE n.empresaId = :empresaId AND n.dataEmissao >= :inicio AND n.dataEmissao < :fim
              AND n.situacao = br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.AUTORIZADA
            GROUP BY n.modelo, i.cfop, COALESCE(i.cstIcms, i.csosn)
            ORDER BY i.cfop, COALESCE(i.cstIcms, i.csosn)
            """)
    java.util.List<br.com.cactusdigital.erp.fiscal.dto.ResumoCfopItem> resumirPorCfop(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("inicio") java.time.Instant inicio,
            @org.springframework.data.repository.query.Param("fim") java.time.Instant fim);
}
