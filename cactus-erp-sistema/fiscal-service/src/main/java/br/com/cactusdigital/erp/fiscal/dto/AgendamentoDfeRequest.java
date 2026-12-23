package br.com.cactusdigital.erp.fiscal.dto;

import jakarta.validation.constraints.NotNull;

/** Liga/desliga a participação da empresa no job agendado (que continua desligado por padrão no serviço). */
public record AgendamentoDfeRequest(@NotNull Long empresaId, boolean ativo) {
}
