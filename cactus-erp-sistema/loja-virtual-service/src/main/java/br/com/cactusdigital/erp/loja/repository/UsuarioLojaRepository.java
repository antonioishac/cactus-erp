package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.UsuarioLoja;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioLojaRepository extends JpaRepository<UsuarioLoja, Long> {

    List<UsuarioLoja> findByLojaIdOrderByNomeAsc(Long lojaId);

    Optional<UsuarioLoja> findByLojaIdAndEmail(Long lojaId, String email);

    boolean existsByLojaId(Long lojaId);

    boolean existsByLojaIdAndEmail(Long lojaId, String email);
}
