package br.com.cactusdigital.erp.fiscal.repository;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeEventoRecebido;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DfeEventoRecebidoRepository extends JpaRepository<DfeEventoRecebido, Long> {

    boolean existsByEmpresaIdAndAmbienteAndNsu(Long empresaId, AmbienteFiscal ambiente, String nsu);
}
