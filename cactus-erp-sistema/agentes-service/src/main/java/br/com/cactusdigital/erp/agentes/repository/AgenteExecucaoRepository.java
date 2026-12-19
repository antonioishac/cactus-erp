package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgenteExecucao;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AgenteExecucaoRepository extends JpaRepository<AgenteExecucao, Long> {

    /** Já há uma rodada deste agente nesta empresa em andamento (e não abandonada)? */
    boolean existsByEmpresaIdAndAgenteAndSituacaoAndInicioAfter(
            Long empresaId, String agente, br.com.cactusdigital.erp.agentes.entity.SituacaoExecucao situacao, Instant inicio);

    Page<AgenteExecucao> findByEmpresaIdOrderByInicioDesc(Long empresaId, Pageable pageable);

    Page<AgenteExecucao> findByEmpresaIdAndAgenteOrderByInicioDesc(Long empresaId, String agente, Pageable pageable);

    /** Tokens (entrada + saída) gastos pela empresa desde o início do mês: base do limite mensal. */
    @Query("select coalesce(sum(e.tokensEntrada + e.tokensSaida), 0) from AgenteExecucao e "
            + "where e.empresaId = :empresaId and e.inicio >= :desde")
    long tokensDesde(@Param("empresaId") Long empresaId, @Param("desde") Instant desde);
}
