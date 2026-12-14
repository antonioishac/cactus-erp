-- Modo canal: a loja com depósito definido lê preço/estoque do ERP e lança nele as saídas das vendas online.
ALTER TABLE loja ADD COLUMN deposito_erp_id BIGINT NULL;
ALTER TABLE variante_produto_loja ADD COLUMN produto_erp_id BIGINT NULL;

-- Outbox dos lançamentos de estoque no ERP (um SAIDA e no máximo um ENTRADA por item de pedido).
CREATE TABLE integracao_estoque (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id          BIGINT        NOT NULL,
    pedido_id        BIGINT        NOT NULL,
    item_pedido_id   BIGINT        NOT NULL,
    variante_id      BIGINT        NOT NULL,
    produto_erp_id   BIGINT        NOT NULL,
    deposito_erp_id  BIGINT        NOT NULL,
    tipo             VARCHAR(8)    NOT NULL COMMENT 'SAIDA | ENTRADA',
    quantidade       DECIMAL(18,6) NOT NULL,
    situacao         VARCHAR(10)   NOT NULL COMMENT 'PENDENTE | REJEITADO | ENVIADO',
    tentativas       INT           NOT NULL DEFAULT 0,
    ultimo_erro      VARCHAR(500)  NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_integracao_item (item_pedido_id, tipo),
    KEY idx_integracao_situacao (situacao, id),
    KEY idx_integracao_variante (variante_id, situacao),
    KEY idx_integracao_loja (loja_id, situacao)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
