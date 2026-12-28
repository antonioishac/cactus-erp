package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.OfertaLoja;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OfertaLojaRepository extends JpaRepository<OfertaLoja, Long> {

    List<OfertaLoja> findByLojaIdOrderByNomeAsc(Long lojaId);

    List<OfertaLoja> findByLojaIdAndSituacaoOrderByNomeAsc(Long lojaId, Situacao situacao);
}
