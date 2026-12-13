package br.com.cactusdigital.erp.financeiro.event;

/** Publicado dentro da transação de negócio; o estorno só é pedido ao contabilidade-service depois do commit. */
public record EstornoContabilSolicitadoEvent(
        Long empresaId,
        String evento,
        Long origemId,
        String motivo) {
}
