package br.com.cactusdigital.erp.common.outbox;

/**
 * {@code PENDENTE}: ainda vai (ou tenta de novo). {@code ENVIADO}: aceito. {@code RECUSADO}: chegou e foi recusado
 * por regra de negócio — reenviar sozinho não adianta; sem regra, o evento fica nas pendências da contabilidade.
 */
public enum SituacaoEnvio {
    PENDENTE,
    ENVIADO,
    RECUSADO
}
