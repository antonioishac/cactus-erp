package br.com.cactusdigital.erp.seguranca.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class TentativasLoginTest {

    private final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-15T10:00:00Z"));
    private final Clock relogio = new Clock() {
        public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId zone) { return this; }
        public Instant instant() { return agora.get(); }
    };
    private final TentativasLogin tentativas = new TentativasLogin(relogio, 3, Duration.ofMinutes(15));

    private void errar(String login, int vezes) {
        for (int i = 0; i < vezes; i++) {
            tentativas.registrarFalha(login);
        }
    }

    @Test
    void bloqueiaDepoisDoLimiteEDesbloqueiaSozinho() {
        errar("admin", 2);
        assertThat(tentativas.bloqueado("admin")).isFalse();

        errar("admin", 1);
        assertThat(tentativas.bloqueado("admin")).isTrue();

        agora.set(agora.get().plus(Duration.ofMinutes(16)));
        assertThat(tentativas.bloqueado("admin")).isFalse();
    }

    @Test
    void acertarAsenhaZeraAContagemEUmLoginNaoAfetaOutro() {
        errar("ana", 2);
        tentativas.registrarSucesso("ana");
        errar("ana", 2);
        errar("bia", 3);

        assertThat(tentativas.bloqueado("ana")).isFalse();
        assertThat(tentativas.bloqueado("bia")).isTrue();
    }

    @Test
    void maiusculasEEspacosNaoContornamOBloqueio() {
        errar("Admin", 2);
        errar(" ADMIN ", 1);

        assertThat(tentativas.bloqueado("admin")).isTrue();
    }

    @Test
    void falhasAntigasNaoSomam() {
        errar("admin", 2);
        agora.set(agora.get().plus(Duration.ofMinutes(20)));
        errar("admin", 2);

        assertThat(tentativas.bloqueado("admin")).isFalse();
    }
}
