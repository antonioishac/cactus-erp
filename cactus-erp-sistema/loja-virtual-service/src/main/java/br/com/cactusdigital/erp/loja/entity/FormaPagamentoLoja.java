package br.com.cactusdigital.erp.loja.entity;

/** Simplificado — sem catálogo configurável nem gateway real integrado nesta fatia (ver CLAUDE.md, "Controle financeiro"). */
public enum FormaPagamentoLoja {
    PIX,
    CARTAO_CREDITO,
    BOLETO,
    /** Na entrega ou retirada, em dinheiro. */
    DINHEIRO,
    /** Na entrega ou retirada, na maquininha. */
    MAQUININHA;

    public boolean naEntrega() {
        return this == DINHEIRO || this == MAQUININHA;
    }
}
