package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.AcessoCliente;
import br.com.cactusdigital.erp.loja.entity.TipoAcesso;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AcessoClienteRepository extends JpaRepository<AcessoCliente, Long> {

    Optional<AcessoCliente> findByTokenHashAndTipo(String tokenHash, TipoAcesso tipo);

    /** {@code FOR UPDATE}: dois cliques no mesmo link não geram duas sessões. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AcessoCliente a WHERE a.tokenHash = :hash AND a.tipo = :tipo")
    Optional<AcessoCliente> buscarParaConsumir(@Param("hash") String hash, @Param("tipo") TipoAcesso tipo);

    /** O pedido de acesso mais recente ainda aberto: só o código dele vale. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AcessoCliente> findFirstByClienteLojaIdAndTipoAndEncerradoEmIsNullOrderByIdDesc(Long clienteLojaId, TipoAcesso tipo);

    long countByClienteLojaIdAndTipoAndEncerradoEmIsNullAndExpiraEmAfter(Long clienteLojaId, TipoAcesso tipo, Instant agora);

    @Modifying
    @Query("DELETE FROM AcessoCliente a WHERE a.expiraEm < :limite")
    int apagarExpirados(@Param("limite") Instant limite);

    @org.springframework.data.jpa.repository.Modifying
    @Query("DELETE FROM AcessoCliente a WHERE a.clienteLojaId = :clienteId")
    int apagarDoCliente(@org.springframework.data.repository.query.Param("clienteId") Long clienteId);
}
