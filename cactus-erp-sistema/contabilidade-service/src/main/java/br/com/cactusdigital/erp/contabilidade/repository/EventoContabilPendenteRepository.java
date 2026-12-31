package br.com.cactusdigital.erp.contabilidade.repository;

import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabilPendente;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface EventoContabilPendenteRepository extends JpaRepository<EventoContabilPendente, Long> {

    /** Sem lock: travar uma linha inexistente criaria gap lock no índice único. */
    @Query("select p.id from EventoContabilPendente p "
            + "where p.empresaId = :empresaId and p.evento = :evento and p.origemId = :origemId")
    Optional<Long> idPorOrigem(Long empresaId, EventoContabil evento, Long origemId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from EventoContabilPendente p where p.id = :id")
    Optional<EventoContabilPendente> travar(Long id);

    @Query("select p from EventoContabilPendente p where p.empresaId = :empresaId and p.cancelado = false "
            + "and (:evento is null or p.evento = :evento)")
    Page<EventoContabilPendente> listar(Long empresaId, EventoContabil evento, Pageable pageable);

    List<EventoContabilPendente> findTop500ByEmpresaIdAndCanceladoFalseOrderByDataLancamentoAscIdAsc(Long empresaId);
}
