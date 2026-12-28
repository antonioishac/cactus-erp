package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.loja.entity.Turno;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class FuncionamentoServiceTest {

    /** 2026-12-28 é segunda-feira. */
    private final List<Turno> turnos = List.of(new Turno(1, LocalTime.of(18, 0), LocalTime.of(2, 0)));

    @Test
    void semTurnosSempreAberta() {
        assertThat(FuncionamentoService.aberta(List.of(), LocalDateTime.of(2026, 12, 28, 3, 0))).isTrue();
    }

    @Test
    void turnoQueViraAMeiaNoite() {
        assertThat(FuncionamentoService.aberta(turnos, LocalDateTime.of(2026, 12, 28, 23, 0))).isTrue();
        assertThat(FuncionamentoService.aberta(turnos, LocalDateTime.of(2026, 12, 29, 1, 59))).isTrue();
        assertThat(FuncionamentoService.aberta(turnos, LocalDateTime.of(2026, 12, 29, 2, 0))).isFalse();
        assertThat(FuncionamentoService.aberta(turnos, LocalDateTime.of(2026, 12, 28, 1, 0))).isFalse();
    }

    @Test
    void proximaAbertura() {
        assertThat(FuncionamentoService.proximaAbertura(turnos, LocalDateTime.of(2026, 12, 28, 10, 0)))
                .isEqualTo(LocalDateTime.of(2026, 12, 28, 18, 0));
        assertThat(FuncionamentoService.proximaAbertura(turnos, LocalDateTime.of(2026, 12, 29, 10, 0)))
                .isEqualTo(LocalDateTime.of(2027, 1, 4, 18, 0));
    }
}
