package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.PagamentoPedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPagamento;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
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

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PagamentoPedido p WHERE p.id = :id")
    Optional<PagamentoPedido> buscarParaAtualizarPorId(@Param("id") Long id);

    List<PagamentoPedido> findByPedidoIdAndSituacao(Long pedidoId, SituacaoPagamento situacao);

    Optional<PagamentoPedido> findFirstByPedidoIdAndSituacao(Long pedidoId, SituacaoPagamento situacao);

    Optional<PagamentoPedido> findFirstByPedidoIdAndSituacaoInOrderByIdDesc(Long pedidoId, List<SituacaoPagamento> situacoes);

    Optional<PagamentoPedido> findFirstByPedidoIdAndChaveIdempotencia(Long pedidoId, String chave);

    Optional<PagamentoPedido> findFirstByPedidoIdOrderByIdDesc(Long pedidoId);

    List<PagamentoPedido> findByPedidoIdOrderByIdAsc(Long pedidoId);

    /** Pagamentos pendentes vencidos (ids; cada um é travado e reavaliado em transação própria). */
    @Query("SELECT p.id FROM PagamentoPedido p WHERE p.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoPagamento.PENDENTE "
            + "AND p.expiraEm IS NOT NULL AND p.expiraEm < :agora")
    List<Long> idsVencidos(@Param("agora") Instant agora);

    /** Cartões recusados neste pedido desde o instante (regra de velocidade do antifraude). */
    @Query("SELECT COUNT(p) FROM PagamentoPedido p WHERE p.pedidoId = :pedidoId "
            + "AND p.formaPagamento = br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja.CARTAO_CREDITO "
            + "AND p.situacao = br.com.cactusdigital.erp.loja.entity.SituacaoPagamento.RECUSADO AND p.dataCriacao > :desde")
    long recusasRecentesDoPedido(@Param("pedidoId") Long pedidoId, @Param("desde") Instant desde);
}
