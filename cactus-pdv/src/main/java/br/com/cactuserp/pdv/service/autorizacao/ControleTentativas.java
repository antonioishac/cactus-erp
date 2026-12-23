package br.com.cactuserp.pdv.service.autorizacao;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite de tentativas falhas por chave (login, hash de crachá ou o terminal inteiro) com bloqueio temporário:
 * {@code maxFalhas} erros seguidos bloqueiam a chave por {@code bloqueio}. Acerto zera o contador. Em memória
 * (o bloqueio some ao reiniciar o PDV — aceitável: reiniciar exige o login do operador).
 */
public class ControleTentativas {

    private record Estado(int falhas, Instant bloqueadoAte) {
    }

    private final int maxFalhas;
    private final Duration bloqueio;
    private final Clock clock;
    private final Map<String, Estado> estados = new ConcurrentHashMap<>();

    public ControleTentativas(int maxFalhas, Duration bloqueio, Clock clock) {
        this.maxFalhas = maxFalhas;
        this.bloqueio = bloqueio;
        this.clock = clock;
    }

    /** Segundos restantes de bloqueio da chave; 0 quando liberada. */
    public long segundosBloqueado(String chave) {
        Estado e = estados.get(chave);
        if (e == null || e.bloqueadoAte() == null) {
            return 0;
        }
        long restante = (long) Math.ceil(Duration.between(clock.instant(), e.bloqueadoAte()).toMillis() / 1000.0);
        if (restante <= 0) {
            estados.remove(chave);
            return 0;
        }
        return restante;
    }

    public void registrarFalha(String chave) {
        estados.merge(chave, new Estado(1, null), (atual, novo) -> {
            int falhas = atual.falhas() + 1;
            return falhas >= maxFalhas
                    ? new Estado(0, clock.instant().plus(bloqueio))
                    : new Estado(falhas, atual.bloqueadoAte());
        });
        if (maxFalhas <= 1) {
            estados.put(chave, new Estado(0, clock.instant().plus(bloqueio)));
        }
    }

    public void registrarSucesso(String chave) {
        estados.remove(chave);
    }
}
