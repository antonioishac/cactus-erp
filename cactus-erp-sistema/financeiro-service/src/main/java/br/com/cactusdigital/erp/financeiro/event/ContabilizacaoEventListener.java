package br.com.cactusdigital.erp.financeiro.event;

import br.com.cactusdigital.erp.financeiro.client.ContabilidadeClient;
import br.com.cactusdigital.erp.financeiro.client.EstornarEventoClientRequest;
import br.com.cactusdigital.erp.financeiro.client.ContabilizarEventoClientRequest;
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

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitar(ContabilizacaoSolicitadaEvent event) {
        try {
            client.contabilizar(new ContabilizarEventoClientRequest(event.empresaId(), event.evento(), event.origemId(),
                    event.valor(), event.dataLancamento(), event.numeroDocumento(),
                    event.principal(), event.juros(), event.multa(), event.desconto()));
        } catch (Exception ex) {
            log.warn("Falha inesperada ao contabilizar (evento={}, origemId={}): {}", event.evento(), event.origemId(), ex.toString());
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void aoSolicitarEstorno(EstornoContabilSolicitadoEvent event) {
        try {
            client.estornar(new EstornarEventoClientRequest(event.empresaId(), event.evento(), event.origemId(), event.motivo()));
        } catch (Exception ex) {
            log.warn("Falha inesperada ao estornar contabilização (evento={}, origemId={}): {}", event.evento(), event.origemId(), ex.toString());
        }
    }
}
