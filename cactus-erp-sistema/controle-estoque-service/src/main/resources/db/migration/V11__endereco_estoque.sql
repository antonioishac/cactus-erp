-- EST-10: endereçamento opcional por depósito. O que não está em nenhum endereço é calculado (saldo - soma).
CREATE TABLE endereco_estoque (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    deposito_id      BIGINT        NOT NULL,
    rua              VARCHAR(10)   NOT NULL,
    predio           VARCHAR(10)   NOT NULL,
    nivel            VARCHAR(10)   NOT NULL,
    posicao          VARCHAR(10)   NOT NULL,
    tipo             VARCHAR(15)   NOT NULL,
    capacidade       DECIMAL(18,6) NULL,
    ativo            BOOLEAN       NOT NULL DEFAULT TRUE,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_endereco (deposito_id, rua, predio, nivel, posicao),
    CONSTRAINT fk_endereco_deposito FOREIGN KEY (deposito_id) REFERENCES deposito (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE saldo_endereco (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    endereco_id      BIGINT        NOT NULL,
    produto_id       BIGINT        NOT NULL,
    quantidade       DECIMAL(18,6) NOT NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_saldo_endereco (endereco_id, produto_id),
    KEY idx_saldo_endereco_produto (produto_id),
    CONSTRAINT fk_saldo_endereco FOREIGN KEY (endereco_id) REFERENCES endereco_estoque (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
