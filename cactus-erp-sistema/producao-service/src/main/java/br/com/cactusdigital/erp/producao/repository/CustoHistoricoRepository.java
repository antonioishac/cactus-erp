package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.entity.CustoHistorico;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustoHistoricoRepository extends JpaRepository<CustoHistorico, Long> {

    Page<CustoHistorico> findByFichaId(Long fichaId, Pageable pageable);
}
