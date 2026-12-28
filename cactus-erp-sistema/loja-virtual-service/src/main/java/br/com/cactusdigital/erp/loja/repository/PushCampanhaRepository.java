package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PushCampanha;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PushCampanhaRepository extends JpaRepository<PushCampanha, Long> {

    List<PushCampanha> findTop100ByLojaIdOrderByIdDesc(Long lojaId);

    List<PushCampanha> findBySituacaoAndAgendadaParaLessThanEqualOrderByIdAsc(String situacao, Instant ate);
}
