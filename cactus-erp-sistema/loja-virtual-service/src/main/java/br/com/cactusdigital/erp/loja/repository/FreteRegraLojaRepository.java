package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.FreteRegraLoja;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FreteRegraLojaRepository extends JpaRepository<FreteRegraLoja, Long> {

    List<FreteRegraLoja> findByLojaIdOrderByCepInicioAscIdAsc(Long lojaId);

    List<FreteRegraLoja> findByLojaIdAndSituacao(Long lojaId, Situacao situacao);
}
