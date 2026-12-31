package br.com.cactusdigital.erp.common.outbox;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Dispara o envio logo após o commit, sem esperar o agendamento. Em outra thread porque a conexão da requisição
 * ainda está presa a ela. Se perder (queda, despacho em curso), o agendamento entrega.
 */
@Slf4j
@Component
@ConditionalOnProperty("cactus.outbox-contabil.ativo")
@RequiredArgsConstructor
public class GatilhoContabil {

    private final DespachanteContabil despachante;
    private final ExecutorService fila =
            Executors.newSingleThreadExecutor(Thread.ofVirtual().name("outbox-contabil-").factory());

    @TransactionalEventListener(classes = OutboxContabil.Gravada.class, phase = TransactionPhase.AFTER_COMMIT,
            fallbackExecution = true)
    public void aoGravar() {
        fila.execute(() -> {
            try {
                despachante.despachar();
            } catch (Exception e) {
                log.warn("Falha no envio contábil, fica para o agendamento: {}", e.toString());
            }
        });
    }

    @PreDestroy
    void encerrar() {
        fila.close();
    }
}
