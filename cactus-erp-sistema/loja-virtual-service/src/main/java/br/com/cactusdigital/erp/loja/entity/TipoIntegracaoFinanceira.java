package br.com.cactusdigital.erp.loja.entity;

public enum TipoIntegracaoFinanceira {
    LANCAR,
    CANCELAR,
    REDUZIR,
    /** Venda no vendas-service (mesma fila dos títulos). */
    VENDA,
    CANCELAR_VENDA
}
