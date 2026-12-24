package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.entity.PerfilPreco;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PerfilPrecoRepository extends JpaRepository<PerfilPreco, Long> {

    Page<PerfilPreco> findByEmpresaId(Long empresaId, Pageable pageable);

    Optional<PerfilPreco> findByEmpresaIdAndNome(Long empresaId, String nome);
}
