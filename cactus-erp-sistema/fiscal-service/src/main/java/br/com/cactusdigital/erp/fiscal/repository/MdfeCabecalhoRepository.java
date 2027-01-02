package br.com.cactusdigital.erp.fiscal.repository;

import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MdfeCabecalhoRepository extends JpaRepository<MdfeCabecalho, Long> {

    /** {@code documentos} (bag única) + o {@code cteCabecalho} singular de cada um na mesma
     * query — o mapper lê série/número/chave do CT-e, então sem o fetch do lado singular o
     * N+1 só mudaria de lugar. Ver {@link br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport}. */
    @Query("""
            SELECT DISTINCT m FROM MdfeCabecalho m
            LEFT JOIN FETCH m.documentos d
            LEFT JOIN FETCH d.cteCabecalho
            LEFT JOIN FETCH d.notaFiscal
            WHERE m.id IN :ids
            """)
    List<MdfeCabecalho> buscarComDocumentos(@Param("ids") List<Long> ids);

    /** CT-e (dentre os informados) já vinculados a um MDF-e NÃO cancelado — cancelado libera o CT-e (ver {@code V8__mdfe_encerramento_cancelamento.sql}). */
    @Query("""
            SELECT d.cteCabecalho.id FROM MdfeDocumentoVinculado d
            WHERE d.cteCabecalho.id IN :cteIds
              AND d.mdfeCabecalho.situacao <> br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.CANCELADA
            """)
    List<Long> buscarCteIdsJaVinculados(@Param("cteIds") List<Long> cteIds);

    /** NF-e (dentre as informadas) em algum MDF-e não cancelado. */
    @Query("""
            SELECT d.notaFiscal.id FROM MdfeDocumentoVinculado d
            WHERE d.notaFiscal.id IN :nfeIds
              AND d.mdfeCabecalho.situacao <> br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.CANCELADA
            """)
    List<Long> buscarNfeIdsJaVinculados(@Param("nfeIds") List<Long> nfeIds);

    /** NF-e de venda autorizadas e ainda fora de manifesto. */
    @Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.NfeDisponivelMdfeResponse(
                n.id, n.serie, n.numero, n.vendaId, n.valorTotal, n.pesoBruto)
            FROM NotaFiscalEletronica n
            WHERE n.empresaId = :empresaId
              AND n.situacao = br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.AUTORIZADA
              AND n.notaOrigemId IS NULL
              AND NOT EXISTS (
                  SELECT 1 FROM MdfeDocumentoVinculado d
                  WHERE d.notaFiscal = n
                    AND d.mdfeCabecalho.situacao <> br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal.CANCELADA)
            ORDER BY n.serie ASC, n.numero ASC
            """)
    List<br.com.cactusdigital.erp.fiscal.dto.NfeDisponivelMdfeResponse> buscarNfesDisponiveis(@Param("empresaId") Long empresaId);

    /** Trava o documento antes de transmitir, para não enviar o mesmo duas vezes à SEFAZ. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM MdfeCabecalho e WHERE e.id = :id")
    Optional<MdfeCabecalho> buscarParaAtualizar(@Param("id") Long id);
}
