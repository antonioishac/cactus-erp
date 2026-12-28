package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.FechamentoEstoque;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FechamentoEstoqueRepository extends JpaRepository<FechamentoEstoque, Long> {

    Optional<FechamentoEstoque> findFirstByEmpresaIdOrderByIdDesc(Long empresaId);

    List<FechamentoEstoque> findTop20ByEmpresaIdOrderByIdDesc(Long empresaId);
}
