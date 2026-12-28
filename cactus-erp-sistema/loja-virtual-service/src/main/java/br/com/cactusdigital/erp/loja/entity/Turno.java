package br.com.cactusdigital.erp.loja.entity;

import java.time.LocalTime;

/** Dia ISO (1 = segunda ... 7 = domingo). {@code fecha <= abre} vira a meia-noite. */
public record Turno(int diaSemana, LocalTime abre, LocalTime fecha) {
}
