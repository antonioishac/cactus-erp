package br.com.cactusdigital.erp.financeiro.dto;

import jakarta.validation.constraints.NotNull;

/** Cancelamento de uma venda do PDV: cancela os recebíveis gerados por {@code vendaRegistroId}. */
public record EstornoRecebiveisVendaPdvRequest(
        @NotNull Long vendaRegistroId,
        @NotNull Long registroCancelamentoId,
        @NotNull Long empresaId) {
}
