package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.NotificacaoLoja;
import br.com.cactusdigital.erp.loja.entity.SituacaoNotificacao;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificacaoLojaRepository extends JpaRepository<NotificacaoLoja, Long> {

    boolean existsByCarrinhoIdAndEvento(Long carrinhoId, EventoNotificacao evento);

    boolean existsByPedidoIdAndEvento(Long pedidoId, EventoNotificacao evento);

    List<NotificacaoLoja> findBySituacaoOrderByIdAsc(SituacaoNotificacao situacao, Pageable pageable);
}
