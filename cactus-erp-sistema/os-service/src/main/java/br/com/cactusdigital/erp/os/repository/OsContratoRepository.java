package br.com.cactusdigital.erp.os.repository;

import br.com.cactusdigital.erp.os.entity.OsContrato;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OsContratoRepository extends JpaRepository<OsContrato, Long> {

    @Query("SELECT c.id FROM OsContrato c WHERE c.ativo = true AND c.proximaData <= :hoje")
    List<Long> idsVencidos(@Param("hoje") LocalDate hoje);

    /** {@code FOR UPDATE}: a geração manual e a agendada não abrem a mesma OS duas vezes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM OsContrato c WHERE c.id = :id")
    Optional<OsContrato> buscarParaAtualizar(@Param("id") Long id);
}
