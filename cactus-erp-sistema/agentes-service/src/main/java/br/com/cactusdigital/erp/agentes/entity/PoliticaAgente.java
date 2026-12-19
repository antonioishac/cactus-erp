package br.com.cactusdigital.erp.agentes.entity;

/** O que acontece com a proposta de um agente. REVISAO é o padrão: o humano aprova antes de mudar qualquer dado. */
public enum PoliticaAgente {
    /** Vai para a fila; só muda o ERP quando alguém aprova. */
    REVISAO,
    /** Aplica sozinho se a confiança atingir o mínimo configurado; senão cai na fila. */
    AUTO,
    /** Só informa (alerta/insight); não há o que aplicar. */
    SOMENTE_SUGERIR
}
