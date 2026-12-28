package br.com.cactusdigital.erp.compras.dto;

import java.time.Instant;

/** O token só aparece aqui, na criação. */
public record CotacaoLinkResponse(String token, Instant expiraEm) {
}
