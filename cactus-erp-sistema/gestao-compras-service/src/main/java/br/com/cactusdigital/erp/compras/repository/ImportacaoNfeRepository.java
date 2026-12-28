package br.com.cactusdigital.erp.compras.repository;

import br.com.cactusdigital.erp.compras.entity.ImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ImportacaoNfeRepository extends JpaRepository<ImportacaoNfe, Long> {

    Optional<ImportacaoNfe> findByChaveAcesso(String chaveAcesso);

    /** Serializa confirmar/estornar/vincular sobre a mesma nota. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM ImportacaoNfe i WHERE i.id = :id")
    Optional<ImportacaoNfe> buscarParaAtualizar(@Param("id") Long id);

    @Query("""
            SELECT i FROM ImportacaoNfe i WHERE (:empresaId IS NULL OR i.empresaId = :empresaId)
              AND (:situacao IS NULL OR i.situacao = :situacao)
              AND (:busca IS NULL OR i.chaveAcesso = :busca OR i.numero = :busca OR i.emitCnpj = :busca
                   OR LOWER(i.emitNome) LIKE LOWER(CONCAT('%', :busca, '%')))
            """)
    Page<ImportacaoNfe> filtrar(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoImportacaoNfe situacao,
            @Param("busca") String busca, Pageable pageable);

    @Query("SELECT i.id FROM ImportacaoNfe i WHERE i.pedidoId = :pedidoId")
    java.util.List<Long> idsDoPedido(@Param("pedidoId") Long pedidoId);

    boolean existsByPedidoIdAndSituacao(Long pedidoId, SituacaoImportacaoNfe situacao);

    boolean existsByChaveAcessoAndSituacao(String chaveAcesso, SituacaoImportacaoNfe situacao);
}
