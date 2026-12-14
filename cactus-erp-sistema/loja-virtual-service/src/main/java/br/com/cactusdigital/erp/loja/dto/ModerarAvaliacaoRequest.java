package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.Size;

/** @param resposta vazio remove a resposta publicada */
public record ModerarAvaliacaoRequest(boolean oculta, @Size(max = 500) String resposta) {
}
