package br.com.cactusdigital.erp.contabilidade.dto;

/** Resultado do reprocessamento em lote (até 500 pendências por chamada, da mais antiga para a mais nova). */
public record ReprocessamentoResponse(int contabilizados, int aindaPendentes) {
}
