package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.loja.dto.CancelarPedidoRequest;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.repository.PedidoRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Cancela pedidos que ficaram {@code AGUARDANDO_PAGAMENTO} além de {@code cactus.loja.pedido.ttl-pagamento-minutos}
 * (default 120): sem isso a reserva de estoque do pedido nunca seria liberada quando o comprador desiste do PIX/boleto.
 * Enquanto houver PIX/boleto pendente dentro da validade, o pedido espera: só expira depois que o título vence.
 * Cada pedido é cancelado na sua própria transação (com lock), então uma corrida com um pagamento que acaba de chegar
 * só faz esse pedido ser pulado — ou, se a aprovação chegar depois, ela é reembolsada.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PedidoExpiracaoService {

    static final String MOTIVO = "Pagamento não confirmado no prazo";

    private final PedidoRepository repository;
    private final PedidoService pedidoService;

    @Value("${cactus.loja.pedido.ttl-pagamento-minutos:120}")
    private long ttlMinutos;

    @TarefaUnica("pedido-expiracao")
    @Scheduled(cron = "${cactus.loja.pedido.expiracao-cron:0 */10 * * * *}")
    public void expirarAgendado() {
        expirarCriadosAntesDe(Instant.now().minus(ttlMinutos, ChronoUnit.MINUTES));
    }

    /** Devolve quantos pedidos foram cancelados. */
    public int expirarCriadosAntesDe(Instant limite) {
        int cancelados = 0;
        for (Long id : repository.buscarIdsPorSituacaoCriadosAntes(SituacaoPedido.AGUARDANDO_PAGAMENTO, limite, Instant.now())) {
            try {
                pedidoService.cancelar(id, new CancelarPedidoRequest(MOTIVO));
                cancelados++;
            } catch (RuntimeException e) {
                // Provável corrida com pagamento/cancelamento manual: o pedido já mudou de estado. Segue com os demais.
                log.info("Pedido {} não expirou: {}", id, e.getMessage());
            }
        }
        if (cancelados > 0) {
            log.info("Pedidos sem pagamento expirados (>{}min): {}", ttlMinutos, cancelados);
        }
        return cancelados;
    }
}
