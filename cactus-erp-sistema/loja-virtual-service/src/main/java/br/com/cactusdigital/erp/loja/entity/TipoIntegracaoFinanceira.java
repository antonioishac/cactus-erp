package br.com.cactusdigital.erp.loja.entity;

public enum TipoIntegracaoFinanceira {
    LANCAR,
    CANCELAR,
    REDUZIR,
    /** Acerto com o entregador: o dinheiro entrou, o título é baixado na conta escolhida. */
    BAIXAR,
    /** Acerto com o entregador: saída da taxa na conta escolhida. */
    TAXA_ENTREGADOR,
    /** Venda no vendas-service (mesma fila dos títulos). */
    VENDA,
    CANCELAR_VENDA,
    /** Devolução parcial refletida na venda. */
    REDUZIR_VENDA
}
