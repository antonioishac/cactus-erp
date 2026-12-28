-- EST-22: desmontagem/fracionamento (um produto vira vários no mesmo depósito).
CREATE TABLE transformacao_estoque (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    deposito_id      BIGINT        NOT NULL,
    produto_id       BIGINT        NOT NULL,
    quantidade       DECIMAL(18,6) NOT NULL,
    custo_total      DECIMAL(18,6) NOT NULL DEFAULT 0,
    usuario_id       BIGINT        NULL,
    observacao       VARCHAR(200)  NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_transformacao_deposito (deposito_id, id),
    CONSTRAINT fk_transformacao_deposito FOREIGN KEY (deposito_id) REFERENCES deposito (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE transformacao_estoque_item (
    transformacao_id BIGINT        NOT NULL,
    sequencia        INT           NOT NULL,
    produto_id       BIGINT        NOT NULL,
    quantidade       DECIMAL(18,6) NOT NULL,
    custo_unitario   DECIMAL(18,6) NOT NULL DEFAULT 0,
    PRIMARY KEY (transformacao_id, sequencia),
    CONSTRAINT fk_transformacao_item FOREIGN KEY (transformacao_id) REFERENCES transformacao_estoque (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
