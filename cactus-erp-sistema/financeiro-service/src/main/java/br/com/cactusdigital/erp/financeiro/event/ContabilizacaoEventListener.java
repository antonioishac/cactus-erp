package br.com.cactusdigital.erp.financeiro.event;

import br.com.cactusdigital.erp.common.outbox.OperacaoContabil;
import br.com.cactusdigital.erp.common.outbox.OutboxContabil;
import br.com.cactusdigital.erp.financeiro.client.ContabilizarEventoClientRequest;
import br.com.cactusdigital.erp.financeiro.client.EstornarEventoClientRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Grava na outbox contábil, dentro da transação de quem publicou: o envio não se perde com a contabilidade fora. */
@Component
@RequiredArgsConstructor
public class ContabilizacaoEventListener {

    private final OutboxContabil outbox;

    @EventListener
    public void aoSolicitar(ContabilizacaoSolicitadaEvent event) {
        outbox.registrar(OperacaoContabil.CONTABILIZAR, event.empresaId(), event.evento(), event.origemId(),
                new ContabilizarEventoClientRequest(event.empresaId(), event.evento(), event.origemId(),
                        event.valor(), event.dataLancamento(), event.numeroDocumento(),
                        event.principal(), event.juros(), event.multa(), event.desconto()));
    }

    @EventListener
    public void aoSolicitarEstorno(EstornoContabilSolicitadoEvent event) {
        outbox.registrar(OperacaoContabil.ESTORNAR, event.empresaId(), event.evento(), event.origemId(),
                new EstornarEventoClientRequest(event.empresaId(), event.evento(), event.origemId(), event.motivo()));
    }
}
