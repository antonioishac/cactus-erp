package br.com.cactusdigital.erp.financeiro.dto;

/** {@code geradas} = parcelas criadas agora; {@code jaExistentes} = parcelas ignoradas por idempotência. */
public record RecebiveisVendaPdvResponse(int geradas, int jaExistentes) {
}
