package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ApontamentoRepository extends JpaRepository<Apontamento, Long> {

    List<Apontamento> findByOrdemIdOrderById(Long ordemId);

    List<Apontamento> findByOrdemIdInAndSituacao(Collection<Long> ordemIds, SituacaoApontamento situacao);

    @Query("select a from Apontamento a join fetch a.ordem o where o.empresaId = :empresaId and a.situacao in :situacoes "
            + "and a.dataCriacao >= :inicio and a.dataCriacao < :fim order by o.id, a.id")
    List<Apontamento> doPeriodo(Long empresaId, Collection<SituacaoApontamento> situacoes, Instant inicio, Instant fim);

    Optional<Apontamento> findByOrdemIdAndChave(Long ordemId, String chave);

    boolean existsByOrdemIdAndSituacaoIn(Long ordemId, Collection<SituacaoApontamento> situacoes);
}
