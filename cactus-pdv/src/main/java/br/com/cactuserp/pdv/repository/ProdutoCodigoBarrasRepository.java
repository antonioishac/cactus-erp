package br.com.cactuserp.pdv.repository;

import br.com.cactuserp.pdv.entity.ProdutoCodigoBarras;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ProdutoCodigoBarrasRepository extends JpaRepository<ProdutoCodigoBarras, Long> {
    Optional<ProdutoCodigoBarras> findByCodigo(String codigo);
}
