package br.com.cactusdigital.erp.seguranca.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.stereotype.Component;

/**
 * Trava temporária contra adivinhação de senha: depois de {@code max} senhas erradas seguidas de um login, ele não
 * entra, nem com a senha certa, até passar a janela da última falha. É por login e fica na memória (some no
 * reinício do serviço), e some sozinha, para que alguém digitando o login do administrador de propósito não o deixe
 * trancado para sempre, como faria a flag {@code bloqueado} do usuário.
 */
@Component
public class TentativasLogin {

    private static final int LIMITE_DE_LOGINS_GUARDADOS = 10_000;

    private final Clock relogio;
    private final int max;
    private final Duration janela;
    private final Map<String, Deque<Instant>> falhas = new ConcurrentHashMap<>();

    @Autowired
    public TentativasLogin(@Value("${cactus.security.login.max-tentativas:5}") int max,
            @Value("${cactus.security.login.bloqueio-minutos:15}") long bloqueioMinutos) {
        this(Clock.systemUTC(), max, Duration.ofMinutes(bloqueioMinutos));
    }

    TentativasLogin(Clock relogio, int max, Duration janela) {
        this.relogio = relogio;
        this.max = max;
        this.janela = janela;
    }

    public boolean bloqueado(String login) {
        Deque<Instant> recentes = falhas.get(chave(login));
        if (recentes == null) {
            return false;
        }
        synchronized (recentes) {
            descartarAntigas(recentes);
            return recentes.size() >= max;
        }
    }

    public void registrarFalha(String login) {
        if (falhas.size() >= LIMITE_DE_LOGINS_GUARDADOS) {
            limpar();
        }
        Deque<Instant> recentes = falhas.computeIfAbsent(chave(login), k -> new ArrayDeque<>());
        synchronized (recentes) {
            descartarAntigas(recentes);
            recentes.addLast(relogio.instant());
        }
    }

    public void registrarSucesso(String login) {
        falhas.remove(chave(login));
    }

    @EventListener
    void aoFalharSenha(AuthenticationFailureBadCredentialsEvent evento) {
        registrarFalha(evento.getAuthentication().getName());
    }

    @EventListener
    void aoAutenticar(AuthenticationSuccessEvent evento) {
        registrarSucesso(evento.getAuthentication().getName());
    }

    private void descartarAntigas(Deque<Instant> recentes) {
        Instant limite = relogio.instant().minus(janela);
        while (!recentes.isEmpty() && recentes.peekFirst().isBefore(limite)) {
            recentes.removeFirst();
        }
    }

    /** Quem erra logins inventados em massa não pode encher a memória: descarta o que já expirou. */
    private void limpar() {
        falhas.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                descartarAntigas(e.getValue());
                return e.getValue().isEmpty();
            }
        });
    }

    private static String chave(String login) {
        return login == null ? "" : login.trim().toLowerCase(Locale.ROOT);
    }
}
