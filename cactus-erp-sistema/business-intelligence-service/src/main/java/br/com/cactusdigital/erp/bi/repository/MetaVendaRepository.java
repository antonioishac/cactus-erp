package br.com.cactusdigital.erp.bi.repository;

import br.com.cactusdigital.erp.bi.entity.MetaVenda;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MetaVendaRepository extends JpaRepository<MetaVenda, Long> {

    Optional<MetaVenda> findByEmpresaIdAndMes(Long empresaId, LocalDate mes);
}
