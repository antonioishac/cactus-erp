package br.com.cactusdigital.erp.loja.entity;

public enum TipoCupom {
    PERCENTUAL,
    VALOR_FIXO,
    /** Zera o frete do pedido (valor 0; vale para o pedido todo, sem restrição de produto/categoria). */
    FRETE_GRATIS
}
