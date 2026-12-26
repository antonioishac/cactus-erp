package br.com.cactusdigital.erp.cadastro.repository;

import br.com.cactusdigital.erp.cadastro.entity.ProdutoRotulagem;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProdutoRotulagemRepository extends JpaRepository<ProdutoRotulagem, Long> {

    Optional<ProdutoRotulagem> findByProdutoId(Long produtoId);
}
