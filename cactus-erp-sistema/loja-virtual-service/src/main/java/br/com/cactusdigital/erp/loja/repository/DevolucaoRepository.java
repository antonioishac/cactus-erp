package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.Devolucao;
import br.com.cactusdigital.erp.loja.entity.SituacaoDevolucao;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DevolucaoRepository extends JpaRepository<Devolucao, Long> {

    boolean existsByPedidoId(Long pedidoId);

    List<Devolucao> findByPedidoIdIn(Collection<Long> pedidoIds);

    @Query("""
            SELECT d FROM Devolucao d
            WHERE (:lojaId IS NULL OR d.lojaId = :lojaId) AND (:situacao IS NULL OR d.situacao = :situacao)
            """)
    Page<Devolucao> filtrar(@Param("lojaId") Long lojaId, @Param("situacao") SituacaoDevolucao situacao, Pageable pageable);

    /** {@code FOR UPDATE}: duas decisões simultâneas não reembolsam duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM Devolucao d WHERE d.id = :id")
    Optional<Devolucao> buscarParaAtualizar(@Param("id") Long id);
}
