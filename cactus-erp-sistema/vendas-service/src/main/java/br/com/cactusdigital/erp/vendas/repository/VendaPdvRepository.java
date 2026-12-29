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

    @Query("""
            SELECT v FROM VendaPdv v
            WHERE v.situacao = :situacao AND v.dataHoraVenda >= :inicio AND v.dataHoraVenda < :fim
              AND (v.vendedorId IS NOT NULL OR EXISTS (
                    SELECT i.id FROM VendaPdvItem i WHERE i.venda = v AND i.vendedorId IS NOT NULL))
            """)
    List<VendaPdv> buscarComVendedorNoPeriodo(
            @Param("situacao") br.com.cactusdigital.erp.vendas.entity.SituacaoVendaPdv situacao,
            @Param("inicio") java.time.Instant inicio, @Param("fim") java.time.Instant fim);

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

    /**
     * Itens a 70% ou menos do preço médio do produto no período (produtos com 10 ou mais itens vendidos).
     * Cada linha: {@code [itemId, vendaId, produtoId, operadorId, preco, media]}.
     */
    @Query(value = """
            SELECT i.id, v.id, i.produto_id, v.pdv_operador_id, i.valor_total / i.quantidade, m.media
            FROM venda_pdv v
            JOIN venda_pdv_item i ON i.venda_pdv_id = v.id
            JOIN (SELECT i2.produto_id, SUM(i2.valor_total) / SUM(i2.quantidade) AS media
                  FROM venda_pdv v2 JOIN venda_pdv_item i2 ON i2.venda_pdv_id = v2.id
                  WHERE v2.empresa_id = :empresaId AND v2.situacao = 'FECHADA' AND v2.data_hora_venda >= :inicio
                    AND i2.cancelado = 0 AND i2.quantidade > 0
                  GROUP BY i2.produto_id HAVING COUNT(*) >= 10) m ON m.produto_id = i.produto_id
            WHERE v.empresa_id = :empresaId AND v.situacao = 'FECHADA' AND v.data_hora_venda >= :inicio
              AND i.cancelado = 0 AND i.quantidade > 0 AND i.valor_total / i.quantidade <= m.media * 0.7
            ORDER BY i.valor_total / i.quantidade / m.media, i.id
            LIMIT 20
            """, nativeQuery = true)
    List<Object[]> precosForaDoPadrao(@Param("empresaId") Long empresaId, @Param("inicio") java.time.Instant inicio);

    @Query("SELECT DISTINCT v FROM VendaPdv v LEFT JOIN FETCH v.itens WHERE v.id IN :ids")
    List<VendaPdv> hidratarItens(@Param("ids") List<Long> ids);

    @Query("SELECT DISTINCT v FROM VendaPdv v LEFT JOIN FETCH v.pagamentos WHERE v.id IN :ids")
    List<VendaPdv> hidratarPagamentos(@Param("ids") List<Long> ids);

    @Query("SELECT DISTINCT v FROM VendaPdv v LEFT JOIN FETCH v.devolucoes WHERE v.id IN :ids")
    List<VendaPdv> hidratarDevolucoes(@Param("ids") List<Long> ids);
}
