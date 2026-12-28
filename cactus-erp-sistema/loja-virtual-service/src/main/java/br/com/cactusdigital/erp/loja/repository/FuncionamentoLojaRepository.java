package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.FuncionamentoLoja;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FuncionamentoLojaRepository extends JpaRepository<FuncionamentoLoja, Long> {

    Optional<FuncionamentoLoja> findByLojaId(Long lojaId);
}
