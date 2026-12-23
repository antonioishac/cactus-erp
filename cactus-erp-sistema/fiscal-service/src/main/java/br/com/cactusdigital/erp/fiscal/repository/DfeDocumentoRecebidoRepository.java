package br.com.cactusdigital.erp.fiscal.repository;

import br.com.cactusdigital.erp.fiscal.dto.DfeDocumentoResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeDocumentoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DfeDocumentoRecebidoRepository extends JpaRepository<DfeDocumentoRecebido, Long> {

    Optional<DfeDocumentoRecebido> findByEmpresaIdAndAmbienteAndChaveAcesso(Long empresaId, AmbienteFiscal ambiente, String chaveAcesso);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DfeDocumentoRecebido d WHERE d.id = :id")
    Optional<DfeDocumentoRecebido> buscarParaAtualizar(@Param("id") Long id);

    /** Lista sem o XML (colunas explícitas). {@code busca} procura na chave, no CNPJ e no nome do emitente. */
    @Query("""
            SELECT new br.com.cactusdigital.erp.fiscal.dto.DfeDocumentoResponse(d.id, d.empresaId, d.ambiente, d.chaveAcesso, d.nsu,
                d.tipoConteudo, d.cnpjEmitente, d.nomeEmitente, d.inscricaoEstadual, d.dataEmissao, d.valorTotal, d.situacaoNfe,
                d.protocolo, d.situacaoManifestacao, d.dataCriacao)
            FROM DfeDocumentoRecebido d
            WHERE (:empresaId IS NULL OR d.empresaId = :empresaId)
              AND (:situacao IS NULL OR d.situacaoManifestacao = :situacao)
              AND (:busca IS NULL OR d.chaveAcesso LIKE CONCAT('%', :busca, '%') OR d.cnpjEmitente LIKE CONCAT('%', :busca, '%')
                   OR LOWER(d.nomeEmitente) LIKE LOWER(CONCAT('%', :busca, '%')))
            """)
    Page<DfeDocumentoResponse> filtrar(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoManifestacaoDfe situacao,
                                       @Param("busca") String busca, Pageable pageable);
}
