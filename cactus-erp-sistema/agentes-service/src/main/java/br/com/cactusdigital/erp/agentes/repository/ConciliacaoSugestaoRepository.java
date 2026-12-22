package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.ConciliacaoSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConciliacaoSugestaoRepository extends JpaRepository<ConciliacaoSugestao, Long> {

    Optional<ConciliacaoSugestao> findByIdAndEmpresaId(Long id, Long empresaId);

    @Query("select s from ConciliacaoSugestao s where s.empresaId = :empresaId "
            + "and (:contaId is null or s.contaBancariaId = :contaId) "
            + "and (:situacao is null or s.situacao = :situacao) order by s.pontuacao desc, s.id")
    Page<ConciliacaoSugestao> buscar(@Param("empresaId") Long empresaId, @Param("contaId") Long contaBancariaId,
            @Param("situacao") SituacaoSugestao situacao, Pageable pageable);

    List<ConciliacaoSugestao> findByEmpresaIdAndContaBancariaIdAndSituacao(Long empresaId, Long contaBancariaId, SituacaoSugestao situacao);

    /** Sugestões ainda abertas ficam obsoletas a cada nova rodada (o extrato/lançamentos mudaram): são recalculadas. */
    @Modifying
    @Query("delete from ConciliacaoSugestao s where s.empresaId = :empresaId and s.contaBancariaId = :contaId and s.situacao = :situacao")
    int apagarPorSituacao(@Param("empresaId") Long empresaId, @Param("contaId") Long contaBancariaId, @Param("situacao") SituacaoSugestao situacao);
}
