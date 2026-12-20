package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.ConfiguracaoLoja;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfiguracaoLojaRepository extends JpaRepository<ConfiguracaoLoja, Long> {

    Optional<ConfiguracaoLoja> findByLojaId(Long lojaId);

    Optional<ConfiguracaoLoja> findByDominioProprio(String dominio);
}
