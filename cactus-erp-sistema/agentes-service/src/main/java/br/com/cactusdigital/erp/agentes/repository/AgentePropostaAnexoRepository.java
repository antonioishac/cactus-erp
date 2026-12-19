package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgentePropostaAnexo;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentePropostaAnexoRepository extends JpaRepository<AgentePropostaAnexo, Long> {

    Optional<AgentePropostaAnexo> findByPropostaId(Long propostaId);
}
