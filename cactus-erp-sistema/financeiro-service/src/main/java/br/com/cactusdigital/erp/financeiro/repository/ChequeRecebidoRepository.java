package br.com.cactusdigital.erp.financeiro.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import br.com.cactusdigital.erp.financeiro.entity.ChequeRecebido;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChequeRecebidoRepository extends JpaRepository<ChequeRecebido, Long> {

    Page<ChequeRecebido> findByClienteId(Long clienteId, Pageable pageable);

    /** Trava o registro: a situação conferida é a mesma que será gravada. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM ChequeRecebido e WHERE e.id = :id")
    Optional<ChequeRecebido> buscarParaAtualizar(@Param("id") Long id);
}
