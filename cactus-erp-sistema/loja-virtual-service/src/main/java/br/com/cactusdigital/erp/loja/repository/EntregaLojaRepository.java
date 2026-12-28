package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.EntregaLoja;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EntregaLojaRepository extends JpaRepository<EntregaLoja, Long> {

    Optional<EntregaLoja> findByLojaId(Long lojaId);
}
