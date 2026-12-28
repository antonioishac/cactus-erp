CREATE TABLE cotacao_link (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    fornecedor_cotacao_id BIGINT       NOT NULL,
    token_hash            CHAR(64)     NOT NULL COMMENT 'SHA-256 do token; o token em si não é gravado',
    expira_em             DATETIME(6)  NOT NULL,
    revogado_em           DATETIME(6)  NULL,
    respondido_em         DATETIME(6)  NULL,
    data_criacao          DATETIME(6)  NOT NULL,
    data_atualizacao      DATETIME(6)  NOT NULL,
    criado_por            VARCHAR(100) NULL,
    atualizado_por        VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cotacao_link_token (token_hash),
    KEY idx_cotacao_link_fornecedor (fornecedor_cotacao_id),
    CONSTRAINT fk_cotacao_link_fornecedor FOREIGN KEY (fornecedor_cotacao_id) REFERENCES fornecedor_cotacao (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
