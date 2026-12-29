package br.com.cactusdigital.erp.vendas.repository;

import br.com.cactusdigital.erp.vendas.entity.Vendedor;
import java.util.Optional;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendedorRepository extends JpaRepository<Vendedor, Long> {

    boolean existsByColaboradorId(Long colaboradorId);

    boolean existsByUsuarioId(Long usuarioId);

    Optional<Vendedor> findByUsuarioId(Long usuarioId);

    Optional<Vendedor> findByColaboradorId(Long colaboradorId);
}
