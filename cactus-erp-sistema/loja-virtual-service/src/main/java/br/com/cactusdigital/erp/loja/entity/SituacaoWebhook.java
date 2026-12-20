package br.com.cactusdigital.erp.loja.entity;

public enum SituacaoWebhook {
    /** Assinatura inválida: registrado só para auditoria, nunca processado. */
    REJEITADO,
    RECEBIDO,
    PROCESSADO,
    /** Assinatura válida mas corpo ilegível ou evento que não interessa. */
    IGNORADO,
    /** Falhou ao aplicar; pode ser reprocessado. */
    ERRO
}
