package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ConferenciaCegaTest {

    @Test
    void modoCegoOcultaAteConferirETravaAContagem() {
        ConferenciaCega c = new ConferenciaCega(true);
        assertThat(c.exibir("R$ 10,00")).isEqualTo(ConferenciaCega.MASCARA);
        assertThat(c.contagemEditavel()).isTrue();
        assertThat(c.podeGravar()).as("primeiro F2 só revela").isFalse();

        c.revelar();
        assertThat(c.exibir("R$ 10,00")).isEqualTo("R$ 10,00");
        assertThat(c.contagemEditavel()).isFalse();
        assertThat(c.podeGravar()).isTrue();
    }

    @Test
    void recontarVoltaAOcultar() {
        ConferenciaCega c = new ConferenciaCega(true);
        c.revelar();
        c.reiniciar();
        assertThat(c.valoresVisiveis()).isFalse();
        assertThat(c.contagemEditavel()).isTrue();
    }

    @Test
    void modoDesligadoSeComportaComoAntes() {
        ConferenciaCega c = new ConferenciaCega(false);
        assertThat(c.exibir("R$ 1,00")).isEqualTo("R$ 1,00");
        assertThat(c.podeGravar()).isTrue();
        assertThat(c.contagemEditavel()).isTrue();
    }
}
