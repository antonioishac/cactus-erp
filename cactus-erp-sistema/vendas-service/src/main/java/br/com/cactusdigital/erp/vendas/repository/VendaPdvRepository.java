package br.com.cactusdigital.erp.vendas.repository;

import br.com.cactusdigital.erp.vendas.entity.VendaPdv;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * {@code VendaPdv} tem 3 coleções irmãs (itens/pagamentos/devoluções) — nenhuma combinação delas cabe
 * numa {@code JOIN FETCH} só ({@code MultipleBagFetchException}), então são hidratadas "por lado", uma
 * query cada, mesma técnica já usada em {@code Pessoa}/{@code OsAbertura}.
 */
public interface VendaPdvRepository extends JpaRepository<VendaPdv, Long> {

    boolean existsByRegistroSincronizacaoId(Long registroSincronizacaoId);

    boolean existsByRegistroCancelamentoId(Long registroCancelamentoId);

    Optional<VendaPdv> findByEmpresaIdAndIdOrigem(Long empresaId, String idOrigem);

    @Query("""
            SELECT v FROM VendaPdv v
            WHERE v.empresaId = :empresaId
              AND v.dataHoraVenda >= :inicio AND v.dataHoraVenda < :fim
              AND (:pdvCaixaId IS NULL OR v.pdvCaixaId = :pdvCaixaId)
              AND (:pdvDispositivoId IS NULL OR v.pdvDispositivoId = :pdvDispositivoId)
            """)
    Page<VendaPdv> buscarPorPeriodo(@Param("empresaId") Long empresaId, @Param("inicio") Instant inicio,
            @Param("fim") Instant fim, @Param("pdvCaixaId") Long pdvCaixaId,
            @Param("pdvDispositivoId") String pdvDispositivoId, Pageable pageable);

    /** Terminais distintos (dispositivo + id + nome mais recente) que já enviaram venda da empresa. */
    @Query("""
            SELECT new br.com.cactusdigital.erp.vendas.dto.TerminalPdvResponse(v.pdvDispositivoId, v.pdvCaixaId, MAX(v.pdvCaixaNome))
            FROM VendaPdv v
            WHERE v.empresaId = :empresaId AND v.pdvDispositivoId IS NOT NULL
            GROUP BY v.pdvDispositivoId, v.pdvCaixaId
            ORDER BY v.pdvDispositivoId, v.pdvCaixaId
            """)
    List<br.com.cactusdigital.erp.vendas.dto.TerminalPdvResponse> listarTerminais(@Param("empresaId") Long empresaId);

    /** Ids das vendas {@code FECHADA} no intervalo, de todas as empresas — mesmo escopo dos relatórios B2B. */
    @Query("""
            SELECT v.id FROM VendaPdv v
            WHERE v.situacao = br.com.cactusdigital.erp.vendas.entity.SituacaoVendaPdv.FECHADA
              AND v.dataHoraVenda >= :inicio AND v.dataHoraVenda < :fim
            """)
    List<Long> buscarIdsFechadasNoPeriodo(@Param("inicio") Instant inicio, @Param("fim") Instant fim);

    @Query("""
            SELECT new br.com.cactusdigital.erp.vendas.dto.OperadorPdvResumo(v.pdvDispositivoId, v.pdvOperadorId, COUNT(v),
                SUM(CASE WHEN v.situacao = br.com.cactusdigital.erp.vendas.entity.SituacaoVendaPdv.CANCELADA THEN 1L ELSE 0L END),
                SUM(CASE WHEN v.situacao = br.com.cactusdigital.erp.vendas.entity.SituacaoVendaPdv.FECHADA THEN v.valorDesconto ELSE 0.0BD END),
                SUM(CASE WHEN v.situacao = br.com.cactusdigital.erp.vendas.entity.SituacaoVendaPdv.FECHADA THEN v.valorTotalProdutos ELSE 0.0BD END))
            FROM VendaPdv v
            WHERE v.empresaId = :empresaId AND v.dataHoraVenda >= :inicio AND v.pdvOperadorId IS NOT NULL
            GROUP BY v.pdvDispositivoId, v.pdvOperadorId
            """)
    List<br.com.cactusdigital.erp.vendas.dto.OperadorPdvResumo> resumirPorOperador(
            @Param("empresaId") Long empresaId, @Param("inicio") java.time.Instant inicio);

    @Query("SELECT DISTINCT v FROM VendaPdv v LEFT JOIN FETCH v.itens WHERE v.id IN :ids")
    List<VendaPdv> hidratarItens(@Param("ids") List<Long> ids);

    @Query("SELECT DISTINCT v FROM VendaPdv v LEFT JOIN FETCH v.pagamentos WHERE v.id IN :ids")
    List<VendaPdv> hidratarPagamentos(@Param("ids") List<Long> ids);

    @Query("SELECT DISTINCT v FROM VendaPdv v LEFT JOIN FETCH v.devolucoes WHERE v.id IN :ids")
    List<VendaPdv> hidratarDevolucoes(@Param("ids") List<Long> ids);
}
