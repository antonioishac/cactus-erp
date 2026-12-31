package br.com.cactusdigital.erp.producao.repository;

import br.com.cactusdigital.erp.producao.dto.ProducaoProdutoResponse;
import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ApontamentoRepository extends JpaRepository<Apontamento, Long> {

    List<Apontamento> findByOrdemIdOrderById(Long ordemId);

    List<Apontamento> findByOrdemIdInAndSituacao(Collection<Long> ordemIds, SituacaoApontamento situacao);

    @Query("select a from Apontamento a join fetch a.ordem o where o.empresaId = :empresaId and a.situacao in :situacoes "
            + "and a.dataCriacao >= :inicio and a.dataCriacao < :fim order by o.id, a.id")
    List<Apontamento> doPeriodo(Long empresaId, Collection<SituacaoApontamento> situacoes, Instant inicio, Instant fim);

    @Query("""
            select new br.com.cactusdigital.erp.producao.dto.ProducaoProdutoResponse(o.produtoId,
                sum(a.quantidadeBoa), sum(coalesce(a.quantidadeRefugo, 0)),
                sum(coalesce(a.custoMaterial, 0) + coalesce(a.custoOperacao, 0)),
                sum(case when o.custoPrevistoUnitario is null then 0 else o.custoPrevistoUnitario * a.quantidadeBoa end),
                sum(case when o.custoPrevistoUnitario is null then 0
                         else coalesce(a.custoMaterial, 0) + coalesce(a.custoOperacao, 0) end))
            from Apontamento a join a.ordem o
            where o.empresaId = :empresaId and a.situacao = :situacao and a.dataCriacao >= :inicio
            group by o.produtoId
            """)
    List<ProducaoProdutoResponse> somarPorProduto(Long empresaId, SituacaoApontamento situacao, Instant inicio);

    Optional<Apontamento> findByOrdemIdAndChave(Long ordemId, String chave);

    /** {@code [ordemId, apontamentoId]} com envio contábil vencido. */
    @Query("select a.ordem.id, a.id from Apontamento a where a.contabilProxima <= :agora and a.situacao in :situacoes "
            + "order by a.contabilProxima")
    List<Object[]> comReenvioContabil(Instant agora, Collection<SituacaoApontamento> situacoes, Pageable pagina);

    boolean existsByOrdemIdAndSituacaoIn(Long ordemId, Collection<SituacaoApontamento> situacoes);
}
