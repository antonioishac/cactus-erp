package br.com.cactusdigital.erp.contabilidade.dto;

/** Resultado de contabilizar um evento: {@code criado=false} significa que a origem já tinha sido contabilizada (idempotência). */
public record ResultadoContabilizacao(LancamentoContabilResponse lancamento, boolean criado) {
}
