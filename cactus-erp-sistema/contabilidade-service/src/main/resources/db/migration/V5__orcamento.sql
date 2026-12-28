CREATE TABLE orcamento (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id        BIGINT        NOT NULL,
    competencia       DATE          NOT NULL COMMENT 'dia 1 do mes',
    conta_id          BIGINT        NOT NULL,
    centro_custo_id   BIGINT        NULL,
    centro_chave      BIGINT        AS (COALESCE(centro_custo_id, 0)) STORED,
    valor             DECIMAL(18,6) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_orcamento (empresa_id, competencia, conta_id, centro_chave),
    CONSTRAINT fk_orcamento_conta FOREIGN KEY (conta_id) REFERENCES plano_conta (id),
    CONSTRAINT fk_orcamento_centro FOREIGN KEY (centro_custo_id) REFERENCES centro_custo (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
