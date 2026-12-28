package br.com.cactusdigital.erp.bi.repository;

import br.com.cactusdigital.erp.bi.entity.EstoqueDiario;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EstoqueDiarioRepository extends JpaRepository<EstoqueDiario, Long> {

    List<EstoqueDiario> findByDataReferenciaBetween(LocalDate de, LocalDate ate);

    List<EstoqueDiario> findByEmpresaIdAndDataReferenciaBetweenOrderByDataReferencia(Long empresaId, LocalDate de, LocalDate ate);
}
