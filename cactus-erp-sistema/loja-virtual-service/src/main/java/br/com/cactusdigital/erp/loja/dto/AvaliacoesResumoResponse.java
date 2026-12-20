package br.com.cactusdigital.erp.loja.dto;

import java.util.Map;

/** @param distribuicao nota (1..5) → quantidade de avaliações publicadas; sempre com as cinco chaves */
public record AvaliacoesResumoResponse(Double notaMedia, long total, Map<Integer, Long> distribuicao) {
}
