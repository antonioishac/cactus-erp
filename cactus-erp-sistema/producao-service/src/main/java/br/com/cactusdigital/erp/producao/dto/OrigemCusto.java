package br.com.cactusdigital.erp.producao.dto;


/** De onde veio o custo do nó. SEM_CUSTO nunca vale zero em silêncio: marca o custo como incompleto. */
public enum OrigemCusto {
    FICHA,
    ESTOQUE_MEDIO,
    CADASTRO_CUSTO,
    CADASTRO_COMPRA,
    SEM_CUSTO
}
