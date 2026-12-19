package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;
import br.com.cactusdigital.erp.agentes.entity.SituacaoProposta;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AgentePropostaRepository extends JpaRepository<AgenteProposta, Long> {

    Optional<AgenteProposta> findByIdAndEmpresaId(Long id, Long empresaId);

    @Query("select p from AgenteProposta p where p.empresaId = :empresaId "
            + "and (:agente is null or p.agente = :agente) "
            + "and (:situacao is null or p.situacao = :situacao) order by p.dataCriacao desc")
    Page<AgenteProposta> buscar(@Param("empresaId") Long empresaId, @Param("agente") String agente,
            @Param("situacao") SituacaoProposta situacao, Pageable pageable);

    /** Já existe proposta viva (pendente ou aplicada) para este item? Evita o agente propor a mesma coisa toda noite. */
    boolean existsByEmpresaIdAndTipoAndReferenciaIdAndSituacaoIn(
            Long empresaId, String tipo, Long referenciaId, Collection<SituacaoProposta> situacoes);

    long countByEmpresaIdAndSituacao(Long empresaId, SituacaoProposta situacao);

    List<AgenteProposta> findByIdInAndEmpresaId(Collection<Long> ids, Long empresaId);

    @Query("select p.agente as agente, p.situacao as situacao, count(p) as total from AgenteProposta p "
            + "where p.empresaId = :empresaId group by p.agente, p.situacao")
    List<ContagemProposta> contagens(@Param("empresaId") Long empresaId);

    interface ContagemProposta {
        String getAgente();
        SituacaoProposta getSituacao();
        long getTotal();
    }
}
