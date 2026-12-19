package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgenteEmpresaRepository extends JpaRepository<AgenteEmpresa, Long> {

    Optional<AgenteEmpresa> findByEmpresaId(Long empresaId);

    List<AgenteEmpresa> findByIaHabilitadaTrue();
}
