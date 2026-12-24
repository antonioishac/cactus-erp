package br.com.cactusdigital.erp.producao.entity;

/** PENDENTE e ESTORNANDO: lançamento no estoque interrompido, a reprocessar. FALHOU: recusado e compensado. */
public enum SituacaoApontamento {
    PENDENTE, CONCLUIDO, FALHOU, ESTORNANDO, ESTORNADO
}
