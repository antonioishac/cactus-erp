package br.com.cactuserp.pdv.service.tef;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * Estado da transação em andamento para a tela de progresso: mensagem atual, tempo decorrido/restante da etapa e
 * pedido de cancelamento. Sem JavaFX — a tela só observa e desenha. Thread-safe (escrito pela thread de fundo,
 * lido pela UI).
 */
public class TefProgressoModel implements TefProgressoListener {

    private final int timeoutSegundos;
    private final Clock clock;
    private volatile String mensagem = "Iniciando...";
    private volatile Instant inicioEtapa;
    private volatile boolean cancelamentoSolicitado;
    private volatile Consumer<String> observador;

    public TefProgressoModel(int timeoutSegundos) {
        this(timeoutSegundos, Clock.systemDefaultZone());
    }

    public TefProgressoModel(int timeoutSegundos, Clock clock) {
        this.timeoutSegundos = Math.max(1, timeoutSegundos);
        this.clock = clock;
        this.inicioEtapa = clock.instant();
    }

    /** Chamado (na thread que mudou a mensagem) a cada nova etapa; a tela deve usar Platform.runLater. */
    public void observar(Consumer<String> observador) {
        this.observador = observador;
    }

    @Override
    public void etapa(String mensagem) {
        this.mensagem = mensagem;
        this.inicioEtapa = clock.instant();
        Consumer<String> o = observador;
        if (o != null) {
            o.accept(mensagem);
        }
    }

    public String mensagem() {
        return mensagem;
    }

    public int timeoutSegundos() {
        return timeoutSegundos;
    }

    public long segundosDecorridos() {
        return Math.max(0, Duration.between(inicioEtapa, clock.instant()).getSeconds());
    }

    public long segundosRestantes() {
        return Math.max(0, timeoutSegundos - segundosDecorridos());
    }

    public boolean tempoEsgotado() {
        return segundosDecorridos() >= timeoutSegundos;
    }

    /** Texto do contador de tempo da etapa atual. */
    public String textoTempo() {
        if (tempoEsgotado()) {
            return "Tempo limite de " + timeoutSegundos + "s esgotado - aguardando a resposta do TEF (a transação será verificada no host).";
        }
        return "Tempo restante: " + segundosRestantes() + "s de " + timeoutSegundos + "s";
    }

    /** Operador pediu para cancelar; honrado apenas entre etapas. */
    public void solicitarCancelamento() {
        this.cancelamentoSolicitado = true;
    }

    @Override
    public boolean cancelamentoSolicitado() {
        return cancelamentoSolicitado;
    }

    public String textoCancelamento() {
        return cancelamentoSolicitado
                ? "Cancelamento solicitado: será aplicado ao fim da operação em andamento (não é possível abortar o PIN pad no meio)."
                : "";
    }
}
