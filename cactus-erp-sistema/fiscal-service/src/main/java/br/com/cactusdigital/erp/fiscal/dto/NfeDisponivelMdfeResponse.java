package br.com.cactusdigital.erp.fiscal.dto;

import java.math.BigDecimal;

/** NF-e autorizada que pode entrar num MDF-e de carga própria. */
public record NfeDisponivelMdfeResponse(
        Long id,
        String serie,
        Long numero,
        Long vendaId,
        BigDecimal valorTotal,
        BigDecimal pesoBruto) {
}
