-- PRD-23: coprodutos e subprodutos do apontamento, com a parte do custo que cada um leva.
CREATE TABLE apontamento_coproduto (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    apontamento_id   BIGINT        NOT NULL,
    produto_id       BIGINT        NOT NULL,
    quantidade       DECIMAL(18,6) NOT NULL,
    percentual_custo DECIMAL(7,4)  NOT NULL DEFAULT 0,
    custo_unitario   DECIMAL(18,6) NULL,
    movimento_id     BIGINT        NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_coproduto_apontamento (apontamento_id),
    CONSTRAINT fk_coproduto_apontamento FOREIGN KEY (apontamento_id) REFERENCES apontamento (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
