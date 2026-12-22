package br.com.cactusdigital.erp.agentes.entity;

/** Ciclo da sugestão de conciliação: o agente só cria PROPOSTA; ACEITA/REJEITADA são sempre decisão humana. */
public enum SituacaoSugestao {
    PROPOSTA, ACEITA, REJEITADA
}
