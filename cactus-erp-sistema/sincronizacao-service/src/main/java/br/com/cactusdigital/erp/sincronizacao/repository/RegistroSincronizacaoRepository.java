package br.com.cactusdigital.erp.sincronizacao.repository;

import br.com.cactusdigital.erp.sincronizacao.entity.RegistroSincronizacao;
import br.com.cactusdigital.erp.sincronizacao.entity.StatusRegistroSincronizacao;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegistroSincronizacaoRepository extends JpaRepository<RegistroSincronizacao, Long> {

    Optional<RegistroSincronizacao> findByChaveIdempotencia(String chaveIdempotencia);

    /** Usado pelo {@code OutboxRelayService} — registros ainda não publicados no RabbitMQ. */
    List<RegistroSincronizacao> findByStatus(StatusRegistroSincronizacao status);

    @Query("""
            SELECT r FROM RegistroSincronizacao r
            WHERE (:status IS NULL OR r.status = :status)
              AND (:lojaId IS NULL OR r.lojaId = :lojaId)
            ORDER BY r.id DESC
            """)
    Page<RegistroSincronizacao> buscar(@Param("status") StatusRegistroSincronizacao status, @Param("lojaId") Long lojaId, Pageable pageable);

    @Query("""
            SELECT r FROM RegistroSincronizacao r
            WHERE r.tipoRegistro = br.com.cactusdigital.erp.sincronizacao.entity.TipoRegistroSincronizacao.LOG_ERRO_PDV
              AND (:lojaId IS NULL OR r.lojaId = :lojaId)
              AND (:dispositivoId IS NULL OR r.dispositivoId = :dispositivoId)
            ORDER BY r.id DESC
            """)
    Page<RegistroSincronizacao> buscarIncidentes(@Param("lojaId") Long lojaId, @Param("dispositivoId") String dispositivoId, Pageable pageable);

    @Query("""
            SELECT r FROM RegistroSincronizacao r
            WHERE r.tipoRegistro = br.com.cactusdigital.erp.sincronizacao.entity.TipoRegistroSincronizacao.INTERVENCAO_PDV
              AND (:lojaId IS NULL OR r.lojaId = :lojaId)
              AND (:dispositivoId IS NULL OR r.dispositivoId = :dispositivoId)
            ORDER BY r.id DESC
            """)
    Page<RegistroSincronizacao> buscarIntervencoes(@Param("lojaId") Long lojaId, @Param("dispositivoId") String dispositivoId, Pageable pageable);

    /** Retorno para o PDV: o que o ERP fez com os registros de uma loja/caixa (sempre escopado por loja). */
    @Query("""
            SELECT r FROM RegistroSincronizacao r
            WHERE r.lojaId = :lojaId
              AND r.dispositivoId = :dispositivoId
              AND r.status IN :status
            ORDER BY r.id DESC
            """)
    Page<RegistroSincronizacao> buscarRetorno(@Param("lojaId") Long lojaId, @Param("dispositivoId") String dispositivoId,
                                              @Param("status") java.util.Collection<StatusRegistroSincronizacao> status, Pageable pageable);
}
