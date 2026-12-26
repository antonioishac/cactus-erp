package br.com.cactusdigital.erp.estoque.dto;

import java.time.LocalDate;

/**
 * Quando o disponível deve acabar. {@code confianca}: {@code ALTA}, {@code MEDIA}, {@code BAIXA} ou
 * {@code INSUFICIENTE} (histórico curto demais: dias e data vêm nulos). Dias e data também vêm nulos
 * quando não há ruptura prevista no horizonte.
 */
public record PrevisaoRupturaResponse(
        Long produtoId,
        Integer diasAteRuptura,
        LocalDate dataRuptura,
        String confianca,
        int diasObservados,
        int diasComVenda) {
}
