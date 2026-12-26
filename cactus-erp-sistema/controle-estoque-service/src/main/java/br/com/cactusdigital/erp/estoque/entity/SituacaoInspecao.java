package br.com.cactusdigital.erp.estoque.entity;

public enum SituacaoInspecao {
    PENDENTE,
    APROVADA,
    REPROVADA,
    /** A entrada que a gerou foi estornada. */
    CANCELADA
}
