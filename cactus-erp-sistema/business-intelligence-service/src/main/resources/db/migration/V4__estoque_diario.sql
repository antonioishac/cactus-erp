-- Histórico diário por empresa para giro e valorização (EST-16). valor_estoque nulo = dia sem carga (nunca zero presumido).
CREATE TABLE estoque_diario (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    data_referencia   DATE          NOT NULL,
    empresa_id        BIGINT        NOT NULL,
    valor_estoque     DECIMAL(18,6) NULL,
    cmv               DECIMAL(18,6) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_estoque_diario (empresa_id, data_referencia),
    KEY idx_estoque_diario_data (data_referencia)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
