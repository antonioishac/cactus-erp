package br.com.cactusdigital.erp.loja.dto;

import java.time.Instant;

public record CartaoTokenResponse(String token, String bandeira, String finalCartao, int validadeMes, int validadeAno, Instant expiraEm) {
}
