package br.com.cactusdigital.erp.vendas.client;

/** Espelha {@code financeiro-service.dto.EstornoRecebiveisVendaPdvRequest}. {@code vendaRegistroId} liga aos recebíveis gerados. */
public record EstornoRecebiveisVendaPdvClientRequest(
        Long vendaRegistroId,
        Long registroCancelamentoId,
        Long empresaId,
        String pdvDispositivoId) {
}
