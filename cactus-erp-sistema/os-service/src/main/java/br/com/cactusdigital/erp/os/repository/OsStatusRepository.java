package br.com.cactusdigital.erp.os.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.os.entity.OsStatus;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OsStatusRepository extends JpaRepository<OsStatus, Long> {

    Optional<OsStatus> findFirstByFinalizaAndSituacaoOrderById(boolean finaliza, Situacao situacao);
}
