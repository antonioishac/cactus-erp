CREATE TABLE devolucao_compra (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT        NOT NULL,
    pedido_id        BIGINT        NOT NULL,
    chave            VARCHAR(64)   NOT NULL COMMENT 'Chave de idempotência enviada por quem registra',
    data_devolucao   DATE          NOT NULL,
    motivo           VARCHAR(250)  NOT NULL,
    usuario_id       BIGINT        NULL,
    valor_total      DECIMAL(18,6) NOT NULL,
    valor_abatido    DECIMAL(18,6) NOT NULL DEFAULT 0,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_devolucao_compra_chave (pedido_id, chave),
    CONSTRAINT fk_devolucao_compra_pedido FOREIGN KEY (pedido_id) REFERENCES pedido_compra (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE devolucao_compra_item (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    devolucao_id          BIGINT        NOT NULL,
    pedido_compra_item_id BIGINT        NOT NULL,
    quantidade            DECIMAL(18,6) NOT NULL,
    deposito_id           BIGINT        NOT NULL,
    lote_id               BIGINT        NULL,
    valor                 DECIMAL(18,6) NOT NULL,
    data_criacao          DATETIME(6)   NOT NULL,
    data_atualizacao      DATETIME(6)   NOT NULL,
    criado_por            VARCHAR(100)  NULL,
    atualizado_por        VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_devolucao_item_pedido_item (pedido_compra_item_id),
    CONSTRAINT fk_devolucao_item_devolucao FOREIGN KEY (devolucao_id) REFERENCES devolucao_compra (id),
    CONSTRAINT fk_devolucao_item_pedido_item FOREIGN KEY (pedido_compra_item_id) REFERENCES pedido_compra_item (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
