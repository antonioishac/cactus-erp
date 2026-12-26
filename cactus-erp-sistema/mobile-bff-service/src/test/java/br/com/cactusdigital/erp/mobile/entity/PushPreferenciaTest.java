package br.com.cactusdigital.erp.mobile.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class PushPreferenciaTest {

    @Test
    void silencioAtravessaMeiaNoiteEAgrupamentoSeguraOEnvio() {
        PushPreferencia p = PushPreferencia.builder()
                .silencioInicio(LocalTime.of(22, 0)).silencioFim(LocalTime.of(7, 0))
                .desligadas("ESTOQUE").agruparMinutos(60).build();

        assertThat(p.emSilencio(LocalTime.of(23, 0))).isTrue();
        assertThat(p.emSilencio(LocalTime.of(6, 59))).isTrue();
        assertThat(p.emSilencio(LocalTime.of(7, 0))).isFalse();
        assertThat(p.aceita(CategoriaAviso.doTipo("reposicao"))).isFalse();
        assertThat(p.aceita(CategoriaAviso.doTipo("pagar-hoje"))).isTrue();

        Instant meioDia = Instant.parse("2026-01-01T12:00:00Z");
        p.setUltimoAviso(meioDia);
        assertThat(p.podeEnviar(meioDia.plusSeconds(1800), ZoneOffset.UTC)).isFalse();
        assertThat(p.podeEnviar(meioDia.plusSeconds(3600), ZoneOffset.UTC)).isTrue();
    }
}
