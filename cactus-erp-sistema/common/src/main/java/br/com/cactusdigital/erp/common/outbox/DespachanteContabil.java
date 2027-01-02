package br.com.cactusdigital.erp.common.outbox;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientResponseException;

/**
 * Entrega a outbox contábil. O receptor é idempotente por (empresa, evento, origem), então repetir é seguro.
 * Indisponibilidade, token e 5xx nunca são desistidos (espera de 30 s dobrando até 1 h); só a recusa de negócio
 * encerra a mensagem.
 */
@Slf4j
@Component
@EnableScheduling
@ConditionalOnProperty("cactus.outbox-contabil.ativo")
@RequiredArgsConstructor
public class DespachanteContabil {

    private static final int LOTE = 100;
    private static final int LOTE_EXPURGO = 1000;
    private static final Duration ESPERA_INICIAL = Duration.ofSeconds(30);
    private static final Duration ESPERA_MAXIMA = Duration.ofHours(1);

    private final OutboxContabilRepositorio repositorio;
    private final EnvioContabil envio;

    @Value("${cactus.outbox-contabil.retencao-dias:90}")
    private int retencaoDias;

    @Scheduled(fixedDelayString = "${cactus.outbox-contabil.expurgo-ms:86400000}",
            initialDelayString = "${cactus.outbox-contabil.expurgo-inicial-ms:600000}")
    @TarefaUnica("outbox-contabil-expurgo")
    public void expurgar() {
        Instant limite = Instant.now().minus(Duration.ofDays(retencaoDias));
        int total = 0;
        int apagadas;
        do {
            apagadas = repositorio.expurgarEnviadas(limite, LOTE_EXPURGO);
            total += apagadas;
        } while (apagadas == LOTE_EXPURGO);
        if (total > 0) {
            log.info("Outbox contábil: {} envios entregues há mais de {} dias apagados", total, retencaoDias);
        }
    }

    @Scheduled(fixedDelayString = "${cactus.outbox-contabil.intervalo-ms:15000}",
            initialDelayString = "${cactus.outbox-contabil.intervalo-ms:15000}")
    @TarefaUnica("outbox-contabil")
    public void despachar() {
        // novas voltas liberam o estorno/ajuste que esperava o lançamento do mesmo fato
        for (int volta = 0; volta < 10; volta++) {
            List<OutboxContabilRepositorio.Mensagem> mensagens = repositorio.vencidas(LOTE);
            if (mensagens.isEmpty()) {
                return;
            }
            for (var mensagem : mensagens) {
                if (!entregar(mensagem)) {
                    return; // contabilidade inalcançável: não adianta insistir com as demais agora
                }
            }
        }
    }

    /** @return {@code false} quando não houve resposta nenhuma do outro lado. */
    private boolean entregar(OutboxContabilRepositorio.Mensagem mensagem) {
        try {
            envio.enviar(mensagem.operacao(), mensagem.corpo());
            repositorio.concluir(mensagem.id(), SituacaoEnvio.ENVIADO, null);
            return true;
        } catch (RestClientResponseException e) {
            String resposta = "HTTP " + e.getStatusCode().value() + " " + e.getResponseBodyAsString();
            if (definitiva(e)) {
                log.info("Contabilidade recusou o envio {}: {}", mensagem.id(), resposta);
                repositorio.concluir(mensagem.id(), SituacaoEnvio.RECUSADO, resposta);
            } else {
                adiar(mensagem, resposta);
            }
            return true;
        } catch (RuntimeException e) {
            adiar(mensagem, e.toString());
            return false;
        }
    }

    private static boolean definitiva(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        // 409 genérico pode ser corrida de gravação: só o "já estornado" é definitivo
        return status == 400 || status == 422
                || (status == 409 && e.getResponseBodyAsString().contains("ESTORNAD"));
    }

    private void adiar(OutboxContabilRepositorio.Mensagem mensagem, String erro) {
        Duration espera = ESPERA_INICIAL.multipliedBy(1L << Math.min(mensagem.tentativas(), 7));
        if (espera.compareTo(ESPERA_MAXIMA) > 0) {
            espera = ESPERA_MAXIMA;
        }
        log.warn("Envio contábil {} falhou (tentativa {}), nova tentativa em {}: {}",
                mensagem.id(), mensagem.tentativas() + 1, espera, erro);
        repositorio.adiar(mensagem.id(), Instant.now().plus(espera), erro);
    }
}
