package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code xCorrecao} do evento 110110: 15 a 1000 caracteres (leiaute de eventos da SEFAZ). */
public record CartaCorrecaoRequest(
        @NotBlank @Size(min = 15, max = 1000) String texto) {
}
