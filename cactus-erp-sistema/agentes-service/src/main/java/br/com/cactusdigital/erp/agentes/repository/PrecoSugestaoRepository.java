package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.PrecoSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Motivo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PrecoSugestaoRepository extends JpaRepository<PrecoSugestao, Long> {

    Optional<PrecoSugestao> findByIdAndEmpresaId(Long id, Long empresaId);

    @Query("select s from PrecoSugestao s where s.empresaId = :empresaId "
            + "and (:situacao is null or s.situacao = :situacao) and (:tipo is null or s.tipo = :tipo) "
            + "and (:produtoId is null or s.produtoId = :produtoId) order by s.id desc")
    Page<PrecoSugestao> buscar(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoSugestao situacao,
            @Param("tipo") Motivo tipo, @Param("produtoId") Long produtoId, Pageable pageable);

    List<PrecoSugestao> findByEmpresaIdAndSituacao(Long empresaId, SituacaoSugestao situacao);

    /** As abertas ficam obsoletas a cada rodada (custo/preço/estoque mudaram): são recalculadas. */
    @Modifying
    @Query("delete from PrecoSugestao s where s.empresaId = :empresaId and s.situacao = :situacao")
    int apagarPorSituacao(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoSugestao situacao);

    @Modifying
    @Query("delete from PrecoSugestao s where s.empresaId = :empresaId and s.situacao = :situacao and s.tipo = :tipo")
    int apagarPorTipo(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoSugestao situacao, @Param("tipo") Motivo tipo);

    @Modifying
    @Query("delete from PrecoSugestao s where s.empresaId = :empresaId and s.situacao = :situacao and s.tipo <> :tipo")
    int apagarForaDoTipo(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoSugestao situacao, @Param("tipo") Motivo tipo);

    @Modifying
    @Query("delete from PrecoSugestao s where s.empresaId = :empresaId and s.situacao = :situacao and s.produtoId in :produtos")
    int apagarDosProdutos(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoSugestao situacao,
            @Param("produtos") java.util.Collection<Long> produtos);
}
