package br.com.cactusdigital.erp.loja.dto;

import java.time.Instant;

/** @param autor só o primeiro nome do comprador */
public record AvaliacaoVitrineResponse(String autor, int nota, String comentario, String resposta, Instant data) {
}
