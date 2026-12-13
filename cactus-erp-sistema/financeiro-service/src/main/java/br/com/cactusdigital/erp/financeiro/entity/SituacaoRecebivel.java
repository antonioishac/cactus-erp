package br.com.cactusdigital.erp.financeiro.entity;

/** {@code A_RECEBER} → {@code RECEBIDO} (baixa); {@code CANCELADO} quando a venda do PDV é cancelada (terminal). */
public enum SituacaoRecebivel {
    A_RECEBER,
    RECEBIDO,
    CANCELADO
}
