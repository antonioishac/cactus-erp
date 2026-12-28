package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PushDispositivo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PushDispositivoRepository extends JpaRepository<PushDispositivo, Long> {

    Optional<PushDispositivo> findByLojaIdAndTokenHash(Long lojaId, String tokenHash);

    List<PushDispositivo> findByLojaIdAndClienteLojaIdAndAtivoTrue(Long lojaId, Long clienteLojaId);

    /** Aparelhos do comprador mais os que acompanham o pedido sem login. */
    @Query("""
            SELECT d FROM PushDispositivo d WHERE d.lojaId = :lojaId AND d.ativo = true AND (d.clienteLojaId = :clienteId
            OR d.id IN (SELECT s.dispositivoId FROM PushDispositivoPedido s WHERE s.pedidoId = :pedidoId))
            """)
    List<PushDispositivo> doPedido(Long lojaId, Long clienteId, Long pedidoId);

    @Modifying
    @Query(value = "INSERT IGNORE INTO push_dispositivo_pedido (dispositivo_id, pedido_id) VALUES (:dispositivoId, :pedidoId)",
            nativeQuery = true)
    void acompanhar(Long dispositivoId, Long pedidoId);

    @Modifying
    @Query(value = "DELETE FROM push_dispositivo_pedido WHERE dispositivo_id = :dispositivoId", nativeQuery = true)
    void deixarDeAcompanhar(Long dispositivoId);

    @Modifying
    @Query(value = "DELETE FROM push_dispositivo_pedido WHERE pedido_id IN (SELECT id FROM pedido WHERE cliente_loja_id = :clienteId)",
            nativeQuery = true)
    void esquecerPedidosDoCliente(Long clienteId);

    List<PushDispositivo> findByClienteLojaId(Long clienteLojaId);

    List<PushDispositivo> findByLojaIdAndAtivoTrueAndAceitaMarketingTrue(Long lojaId);
}
