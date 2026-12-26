package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.entity.CentroTrabalho;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CentroTrabalhoRepository extends JpaRepository<CentroTrabalho, Long> {

    List<CentroTrabalho> findByEmpresaIdOrderByNome(Long empresaId);

    boolean existsByEmpresaIdAndNomeAndIdNot(Long empresaId, String nome, Long id);
}
