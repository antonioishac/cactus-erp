package br.com.cactusdigital.erp.loja.entity;

/**
 * Detalhe de delivery por cima de {@link SituacaoPedido}, para não mudar o fluxo de quem não usa:
 * EM_PREPARO e PRONTO ficam em EM_SEPARACAO; SAIU_PARA_ENTREGA fica em ENVIADO.
 */
public enum EtapaDelivery {
    EM_PREPARO,
    PRONTO,
    SAIU_PARA_ENTREGA
}
