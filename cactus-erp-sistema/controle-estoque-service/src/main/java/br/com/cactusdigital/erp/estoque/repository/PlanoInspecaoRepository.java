package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.PlanoInspecao;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlanoInspecaoRepository extends JpaRepository<PlanoInspecao, Long> {

    Optional<PlanoInspecao> findByEmpresaIdAndProdutoId(Long empresaId, Long produtoId);

    Page<PlanoInspecao> findByEmpresaId(Long empresaId, Pageable pageable);
}
