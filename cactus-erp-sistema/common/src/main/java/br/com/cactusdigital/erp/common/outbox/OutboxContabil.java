package br.com.cactusdigital.erp.common.outbox;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** Grava o pedido à contabilidade na mesma transação do fato de negócio: os dois valem, ou nenhum. */
@Component
@ConditionalOnProperty("cactus.outbox-contabil.ativo")
@RequiredArgsConstructor
public class OutboxContabil {

    private final OutboxContabilRepositorio repositorio;
    private final ObjectMapper json;
    private final ApplicationEventPublisher eventos;

    /** Avisa o despachante de que há mensagem nova (só depois do commit). */
    record Gravada() {
    }

    public void registrar(OperacaoContabil operacao, Long empresaId, String evento, Long origemId, Object corpo) {
        repositorio.inserir(operacao, empresaId, evento, origemId, json.writeValueAsString(corpo));
        eventos.publishEvent(new Gravada());
    }
}
