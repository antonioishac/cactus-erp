package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PushAutomacao;
import br.com.cactusdigital.erp.loja.entity.TipoAutomacaoPush;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushAutomacaoRepository extends JpaRepository<PushAutomacao, Long> {

    List<PushAutomacao> findByLojaId(Long lojaId);

    Optional<PushAutomacao> findByLojaIdAndTipo(Long lojaId, TipoAutomacaoPush tipo);

    List<PushAutomacao> findByAtivaTrueOrderByLojaIdAscIdAsc();
}
