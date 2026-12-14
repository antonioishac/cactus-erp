package br.com.cactusdigital.erp.loja.entity;

public enum SituacaoIntegracao {
    /** Ainda não enviado, ou sem resposta do ERP: pode ou não ter sido lançado (o ERP ignora repetição). */
    PENDENTE,
    /** O ERP recusou (ex.: sem saldo): certamente não foi lançado. Continua sendo tentado. */
    REJEITADO,
    ENVIADO
}
