package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PersonalizacaoLoja;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PersonalizacaoLojaRepository extends JpaRepository<PersonalizacaoLoja, Long> {

    Optional<PersonalizacaoLoja> findByLojaId(Long lojaId);
}
