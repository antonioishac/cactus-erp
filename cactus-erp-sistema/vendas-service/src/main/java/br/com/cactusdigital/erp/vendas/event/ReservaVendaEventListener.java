package br.com.cactusdigital.erp.vendas.event;

import br.com.cactusdigital.erp.vendas.client.EstoqueClient;
import br.com.cactusdigital.erp.vendas.client.ReservaClientRequest;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Reserva o que a venda em rascunho pede, depois do commit e sem derrubar a operação: se o estoque estiver fora ou o
 * saldo não cobrir tudo, a confirmação continua conferindo o disponível. A validade evita rascunho esquecido segurando saldo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservaVendaEventListener {

    private final EstoqueClient estoqueClient;

    @Value("${cactus.vendas.reserva-validade-dias:7}")
    private long validadeDias;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void reservar(ReservaVendaSolicitadaEvent evento) {
        try {
            estoqueClient.reservarVenda(evento.vendaId(), new ReservaClientRequest(
                    evento.itens(), Instant.now().plus(Duration.ofDays(validadeDias)), true));
        } catch (RuntimeException e) {
            log.warn("Falha ao atualizar a reserva de estoque da venda {}: {}", evento.vendaId(), e.getMessage());
        }
    }
}
