package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Estorno do lançamento gerado por (empresa, evento, origemId) — a mesma chave da contabilização. */
public record EstornarEventoRequest(
        @NotNull Long empresaId,
        @NotNull EventoContabil evento,
        @NotNull Long origemId,
        @NotBlank @Size(max = 250) String motivo) {
}
