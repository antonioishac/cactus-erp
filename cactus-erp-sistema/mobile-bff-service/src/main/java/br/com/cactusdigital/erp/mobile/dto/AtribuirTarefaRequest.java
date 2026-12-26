package br.com.cactusdigital.erp.mobile.dto;

import jakarta.validation.constraints.Size;

/** Sem responsável = volta para a fila de todos. */
public record AtribuirTarefaRequest(Long responsavelId, @Size(max = 120) String responsavelNome) {
}
