package br.com.cactusdigital.erp.vendas.event;

import br.com.cactusdigital.erp.vendas.client.AjustarEventoClientRequest;
import br.com.cactusdigital.erp.vendas.client.ContabilidadeClient;
import br.com.cactusdigital.erp.vendas.client.EstornarEventoClientRequest;
import br.com.cactusdigital.erp.vendas.client.ContabilizarEventoClientRequest;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Envia o evento ao contabilidade-service somente após o commit; nada aqui pode propagar exceção. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ContabilizacaoEventListener {

    private final ContabilidadeClient client;

    /**
     * Após o commit a conexão do banco ainda está presa à thread da requisição: a chamada remota vai para esta fila
     * (uma thread virtual, na ordem de chegada). O cliente usa Client Credentials, não depende da requisição.
     */
    private final ExecutorService fila =
            Executors.newSingleThreadExecutor(Thread.ofVirtual().name("contabilizacao-").factory());

    @PreDestroy
    void encerrar() {
        fila.close();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitar(ContabilizacaoSolicitadaEvent event) {
        fila.execute(() -> {
            try {
                client.contabilizar(new ContabilizarEventoClientRequest(event.empresaId(), event.evento(), event.origemId(),
                        event.valor(), event.dataLancamento(), event.numeroDocumento()));
            } catch (Exception ex) {
                log.warn("Falha inesperada ao contabilizar (evento={}, origemId={}): {}", event.evento(), event.origemId(), ex.toString());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitarEstorno(EstornoContabilSolicitadoEvent event) {
        fila.execute(() -> {
            try {
                client.estornar(new EstornarEventoClientRequest(event.empresaId(), event.evento(), event.origemId(), event.motivo()));
            } catch (Exception ex) {
                log.warn("Falha inesperada ao estornar contabilização (evento={}, origemId={}): {}", event.evento(), event.origemId(), ex.toString());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitarAjuste(AjusteContabilSolicitadoEvent event) {
        fila.execute(() -> {
            try {
                client.ajustar(new AjustarEventoClientRequest(event.empresaId(), event.evento(), event.origemId(),
                        event.valorFinal(), event.motivo()));
            } catch (Exception ex) {
                log.warn("Falha inesperada ao ajustar contabilização (evento={}, origemId={}): {}",
                        event.evento(), event.origemId(), ex.toString());
            }
        });
    }
}
