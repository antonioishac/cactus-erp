package br.com.cactusdigital.erp.crm.repository;

import br.com.cactusdigital.erp.crm.entity.Atividade;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AtividadeRepository extends JpaRepository<Atividade, Long> {

    /** Agenda: filtros opcionais; {@code atrasadas} = não concluída com data/hora anterior a {@code agora}. */
    @Query("""
            SELECT a FROM Atividade a
            WHERE (:leadId IS NULL OR a.lead.id = :leadId)
              AND (:oportunidadeId IS NULL OR a.oportunidade.id = :oportunidadeId)
              AND (:responsavelId IS NULL OR a.responsavelId = :responsavelId)
              AND (:concluida IS NULL OR a.concluida = :concluida)
              AND (:atrasadas = FALSE OR (a.concluida = FALSE AND a.dataHora < :agora))
            """)
    Page<Atividade> buscar(
            @Param("leadId") Long leadId, @Param("oportunidadeId") Long oportunidadeId,
            @Param("responsavelId") Long responsavelId, @Param("concluida") Boolean concluida,
            @Param("atrasadas") boolean atrasadas, @Param("agora") Instant agora, Pageable pageable);
}
