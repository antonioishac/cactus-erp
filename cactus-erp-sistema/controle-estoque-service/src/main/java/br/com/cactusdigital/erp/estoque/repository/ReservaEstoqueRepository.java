package br.com.cactusdigital.erp.estoque.repository;

import br.com.cactusdigital.erp.estoque.entity.OrigemReserva;
import br.com.cactusdigital.erp.estoque.entity.ReservaEstoque;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservaEstoqueRepository extends JpaRepository<ReservaEstoque, Long> {

    /** Só a chave: não carrega a entidade, para que a leitura travada depois do saldo traga o estado atual. */
    record Chave(Long produtoId, Long depositoId) {
    }

    @Query("SELECT new br.com.cactusdigital.erp.estoque.repository.ReservaEstoqueRepository$Chave(r.produtoId, r.depositoId) "
            + "FROM ReservaEstoque r WHERE r.origemTipo = :tipo AND r.origemId = :origemId")
    List<Chave> chavesDaOrigem(@Param("tipo") OrigemReserva tipo, @Param("origemId") Long origemId);

    @Query("SELECT new br.com.cactusdigital.erp.estoque.repository.ReservaEstoqueRepository$Chave(r.produtoId, r.depositoId) "
            + "FROM ReservaEstoque r WHERE r.situacao = br.com.cactusdigital.erp.estoque.entity.SituacaoReserva.ATIVA AND r.expiraEm < :agora "
            + "GROUP BY r.produtoId, r.depositoId")
    List<Chave> chavesExpiradas(@Param("agora") Instant agora);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReservaEstoque r WHERE r.origemTipo = :tipo AND r.origemId = :origemId "
            + "AND r.produtoId = :produtoId AND r.depositoId = :depositoId")
    Optional<ReservaEstoque> travar(@Param("tipo") OrigemReserva tipo, @Param("origemId") Long origemId,
            @Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ReservaEstoque r WHERE r.produtoId = :produtoId AND r.depositoId = :depositoId "
            + "AND r.situacao = br.com.cactusdigital.erp.estoque.entity.SituacaoReserva.ATIVA AND r.expiraEm < :agora")
    List<ReservaEstoque> travarExpiradas(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId,
            @Param("agora") Instant agora);

    @Query("SELECT r FROM ReservaEstoque r WHERE (:produtoId IS NULL OR r.produtoId = :produtoId) "
            + "AND (:depositoId IS NULL OR r.depositoId = :depositoId) "
            + "AND (:tipo IS NULL OR r.origemTipo = :tipo) AND (:origemId IS NULL OR r.origemId = :origemId) "
            + "AND (:soAtivas = false OR r.situacao = br.com.cactusdigital.erp.estoque.entity.SituacaoReserva.ATIVA) "
            + "AND (:empresaId IS NULL OR r.depositoId IN (SELECT d.id FROM Deposito d WHERE d.empresaId = :empresaId))")
    Page<ReservaEstoque> buscar(@Param("produtoId") Long produtoId, @Param("depositoId") Long depositoId,
            @Param("tipo") OrigemReserva tipo, @Param("origemId") Long origemId, @Param("soAtivas") boolean soAtivas,
            @Param("empresaId") Long empresaId, Pageable pageable);
}
