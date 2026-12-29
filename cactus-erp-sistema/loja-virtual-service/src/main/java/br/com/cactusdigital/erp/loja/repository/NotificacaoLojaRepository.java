package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificacaoLojaRepository extends JpaRepository<NotificacaoLoja, Long> {

    /** Mensagens já enviadas ou na fila de pedidos do comprador: some o destinatário e o texto. */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("""
            UPDATE NotificacaoLoja n SET n.destinatario = 'removido', n.assunto = 'removido', n.corpo = 'removido'
            WHERE n.pedidoId IN (SELECT p.id FROM Pedido p WHERE p.clienteLoja.id = :clienteId)
               OR n.destinatario = :email
            """)
    int anonimizarDoComprador(@org.springframework.data.repository.query.Param("clienteId") Long clienteId,
            @org.springframework.data.repository.query.Param("email") String email);

    boolean existsByCarrinhoIdAndEvento(Long carrinhoId, EventoNotificacao evento);

    boolean existsByMensalidadeIdAndEvento(Long mensalidadeId, EventoNotificacao evento);

    boolean existsByPedidoIdAndEvento(Long pedidoId, EventoNotificacao evento);

    @org.springframework.data.jpa.repository.Query("""
            SELECT n FROM NotificacaoLoja n
            WHERE n.situacao = :situacao AND (n.proximaTentativa IS NULL OR n.proximaTentativa <= :agora)
            ORDER BY n.id
            """)
    List<NotificacaoLoja> prontasParaEnvio(@org.springframework.data.repository.query.Param("situacao") SituacaoNotificacao situacao,
            @org.springframework.data.repository.query.Param("agora") java.time.Instant agora, Pageable pageable);
}
