package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.TemaLoja;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TemaLojaRepository extends JpaRepository<TemaLoja, Long> {

    Optional<TemaLoja> findByLojaId(Long lojaId);
}
