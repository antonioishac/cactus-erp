package br.com.cactusdigital.erp.loja.entity;

public enum EventoNotificacao {
    PEDIDO_CRIADO,
    PEDIDO_PAGO,
    PEDIDO_ENVIADO,
    PEDIDO_ENTREGUE,
    PEDIDO_CANCELADO,
    CARRINHO_ABANDONADO,
    ACESSO_CONTA,
    DEVOLUCAO_SOLICITADA,
    DEVOLUCAO_APROVADA,
    DEVOLUCAO_RECUSADA,
    DEVOLUCAO_CONCLUIDA,
    MENSALIDADE_GERADA,
    MENSALIDADE_VENCIDA,
    /** Aviso ao lojista (não ao comprador) de que entrou um pedido. */
    NOVO_PEDIDO_LOJISTA
}
