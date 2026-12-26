package br.com.cactusdigital.erp.mobile.repository;

import br.com.cactusdigital.erp.mobile.entity.AlertaHistorico;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlertaHistoricoRepository extends JpaRepository<AlertaHistorico, Long> {

    @org.springframework.data.jpa.repository.Query("select distinct a.empresaId from AlertaHistorico a")
    java.util.List<Long> empresas();

    List<AlertaHistorico> findByEmpresaIdAndTipoIn(Long empresaId, Collection<String> tipos);

    Optional<AlertaHistorico> findByIdAndEmpresaId(Long id, Long empresaId);

    @Query("""
            select a from AlertaHistorico a
            where a.empresaId = :empresaId
              and (:tipo is null or a.tipo = :tipo)
              and (:incluirResolvidos = true or a.resolvidoEm is null)
            order by a.ultimaOcorrencia desc, a.id desc
            """)
    Page<AlertaHistorico> buscar(
            @Param("empresaId") Long empresaId,
            @Param("tipo") String tipo,
            @Param("incluirResolvidos") boolean incluirResolvidos,
            Pageable pageable);

    @Modifying
    @Query("delete from AlertaHistorico a where a.ultimaOcorrencia < :limite")
    int apagarAnterioresA(@Param("limite") Instant limite);

    @org.springframework.data.jpa.repository.Query("select a from AlertaHistorico a where a.empresaId = :empresaId "
            + "and a.grave = true and a.resolvidoEm is null and a.primeiraOcorrencia >= :desde")
    java.util.List<br.com.cactusdigital.erp.mobile.entity.AlertaHistorico> gravesAbertosDesde(
            @org.springframework.data.repository.query.Param("empresaId") Long empresaId,
            @org.springframework.data.repository.query.Param("desde") java.time.Instant desde);
}
