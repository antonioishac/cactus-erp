CREATE TABLE titulo_recorrente (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id             BIGINT        NOT NULL,
    tipo                   VARCHAR(10)   NOT NULL COMMENT 'PAGAR | RECEBER',
    pessoa_id              BIGINT        NOT NULL COMMENT 'fornecedor (PAGAR) ou cliente (RECEBER)',
    natureza_financeira_id BIGINT        NOT NULL,
    tipo_documento_id      BIGINT        NOT NULL,
    descricao              VARCHAR(250)  NOT NULL,
    valor                  DECIMAL(18,6) NOT NULL,
    dia_vencimento         INT           NOT NULL,
    inicio                 DATE          NOT NULL COMMENT 'dia 1 da primeira competencia',
    fim                    DATE          NULL,
    ativo                  BOOLEAN       NOT NULL,
    data_criacao           DATETIME(6)   NOT NULL,
    data_atualizacao       DATETIME(6)   NOT NULL,
    criado_por             VARCHAR(100)  NULL,
    atualizado_por         VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_titulo_recorrente_empresa (empresa_id, ativo)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE titulo_recorrente_geracao (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT       NOT NULL,
    recorrente_id    BIGINT       NOT NULL,
    competencia      DATE         NOT NULL,
    titulo_id        BIGINT       NOT NULL,
    data_criacao     DATETIME(6)  NOT NULL,
    data_atualizacao DATETIME(6)  NOT NULL,
    criado_por       VARCHAR(100) NULL,
    atualizado_por   VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_titulo_recorrente_competencia (recorrente_id, competencia),
    CONSTRAINT fk_geracao_recorrente FOREIGN KEY (recorrente_id) REFERENCES titulo_recorrente (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
