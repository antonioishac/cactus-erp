package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgenteConfig;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgenteConfigRepository extends JpaRepository<AgenteConfig, Long> {

    Optional<AgenteConfig> findByEmpresaIdAndAgente(Long empresaId, String agente);

    List<AgenteConfig> findByEmpresaId(Long empresaId);
}
