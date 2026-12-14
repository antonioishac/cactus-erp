package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PagamentoPedidoRepository extends JpaRepository<PagamentoPedido, Long> {

    /** {@code FOR UPDATE}: dois webhooks do mesmo evento em paralelo são serializados e o segundo vê o estado final. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PagamentoPedido p WHERE p.gateway = :gateway AND p.referenciaExterna = :referencia")
    Optional<PagamentoPedido> buscarParaAtualizar(@Param("gateway") String gateway, @Param("referencia") String referencia);

    java.util.List<PagamentoPedido> findByPedidoIdAndSituacao(Long pedidoId, SituacaoPagamento situacao);

    Optional<PagamentoPedido> findFirstByPedidoIdAndSituacao(Long pedidoId, SituacaoPagamento situacao);
}
