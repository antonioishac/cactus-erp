package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.QualidadeSugestao;
import br.com.cactusdigital.erp.agentes.entity.SituacaoSugestao;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QualidadeSugestaoRepository extends JpaRepository<QualidadeSugestao, Long> {

    Optional<QualidadeSugestao> findByIdAndEmpresaId(Long id, Long empresaId);

    @Query("select s from QualidadeSugestao s where s.empresaId = :empresaId "
            + "and (:situacao is null or s.situacao = :situacao) and (:tipo is null or s.tipo = :tipo) "
            + "and (:produtoId is null or s.produtoId = :produtoId) order by s.id desc")
    Page<QualidadeSugestao> buscar(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoSugestao situacao,
            @Param("tipo") ProblemaQualidade tipo, @Param("produtoId") Long produtoId, Pageable pageable);

    List<QualidadeSugestao> findByEmpresaIdAndSituacao(Long empresaId, SituacaoSugestao situacao);

    /** As abertas ficam obsoletas a cada rodada (o cadastro mudou): são recalculadas. */
    @Modifying
    @Query("delete from QualidadeSugestao s where s.empresaId = :empresaId and s.situacao = :situacao")
    int apagarPorSituacao(@Param("empresaId") Long empresaId, @Param("situacao") SituacaoSugestao situacao);
}
