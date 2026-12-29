package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgentePrecoModelo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentePrecoModeloRepository extends JpaRepository<AgentePrecoModelo, Long> {

    List<AgentePrecoModelo> findByEmpresaIdOrderByModelo(Long empresaId);

    Optional<AgentePrecoModelo> findByEmpresaIdAndModelo(Long empresaId, String modelo);

    Optional<AgentePrecoModelo> findByIdAndEmpresaId(Long id, Long empresaId);
}
