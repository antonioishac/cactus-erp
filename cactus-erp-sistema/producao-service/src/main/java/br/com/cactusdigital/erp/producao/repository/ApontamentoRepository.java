package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApontamentoRepository extends JpaRepository<Apontamento, Long> {

    List<Apontamento> findByOrdemIdOrderById(Long ordemId);

    List<Apontamento> findByOrdemIdInAndSituacao(Collection<Long> ordemIds, SituacaoApontamento situacao);

    Optional<Apontamento> findByOrdemIdAndChave(Long ordemId, String chave);

    boolean existsByOrdemIdAndSituacaoIn(Long ordemId, Collection<SituacaoApontamento> situacoes);
}
