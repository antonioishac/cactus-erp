package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.PaginaLoja;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaginaLojaRepository extends JpaRepository<PaginaLoja, Long> {

    List<PaginaLoja> findByLojaIdOrderByTituloAsc(Long lojaId);

    Optional<PaginaLoja> findByLojaIdAndSlug(Long lojaId, String slug);

    boolean existsByLojaIdAndSlug(Long lojaId, String slug);
}
