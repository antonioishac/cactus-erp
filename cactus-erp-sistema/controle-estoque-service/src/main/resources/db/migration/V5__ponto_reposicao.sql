-- EST-06: mínimo, máximo e ponto de pedido por produto x depósito. Mínimo nulo = vale o do produto (cadastro-base).
CREATE TABLE ponto_reposicao (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    produto_id       BIGINT        NOT NULL,
    deposito_id      BIGINT        NOT NULL,
    estoque_minimo   DECIMAL(18,6) NULL,
    estoque_maximo   DECIMAL(18,6) NULL,
    ponto_pedido     DECIMAL(18,6) NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ponto_reposicao (produto_id, deposito_id),
    KEY idx_ponto_reposicao_deposito (deposito_id),
    CONSTRAINT fk_ponto_reposicao_deposito FOREIGN KEY (deposito_id) REFERENCES deposito (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
