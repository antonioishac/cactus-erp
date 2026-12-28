-- EST-23: fechamento de período. Vale o último registro da empresa; data_limite nula = reaberto.
CREATE TABLE fechamento_estoque (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT       NOT NULL,
    data_limite      DATE         NULL,
    observacao       VARCHAR(200) NULL,
    data_criacao     DATETIME(6)  NOT NULL,
    data_atualizacao DATETIME(6)  NOT NULL,
    criado_por       VARCHAR(100) NULL,
    atualizado_por   VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_fechamento_empresa (empresa_id, id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
