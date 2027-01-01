package br.com.cactusdigital.erp.loja.entity;

/** Como o comprador recebe o valor de uma devolução concluída. */
public enum FormaReembolso {
    /** Estorno no meio de pagamento original (gateway). */
    DINHEIRO,
    /** Vale-troca: cupom de valor fixo, uso único, para a próxima compra na mesma loja. */
    VALE_TROCA,
    /** Nada volta em dinheiro: o comprador recebe outra variante do mesmo produto. */
    TROCA
}
