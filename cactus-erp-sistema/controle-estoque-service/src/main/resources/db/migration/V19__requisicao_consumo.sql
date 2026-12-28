-- EST-24: requisição de consumo interno por centro de custo (o nome é retrato do cadastro contábil).
CREATE TABLE requisicao_consumo (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    deposito_id       BIGINT        NOT NULL,
    centro_custo_id   BIGINT        NOT NULL,
    centro_custo_nome VARCHAR(150)  NOT NULL,
    situacao          VARCHAR(15)   NOT NULL,
    observacao        VARCHAR(200)  NULL,
    custo_total       DECIMAL(18,6) NOT NULL DEFAULT 0,
    data_atendimento  DATETIME(6)   NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_requisicao_deposito (deposito_id, id),
    KEY idx_requisicao_atendimento (situacao, data_atendimento),
    CONSTRAINT fk_requisicao_deposito FOREIGN KEY (deposito_id) REFERENCES deposito (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE requisicao_consumo_item (
    requisicao_id  BIGINT        NOT NULL,
    sequencia      INT           NOT NULL,
    produto_id     BIGINT        NOT NULL,
    quantidade     DECIMAL(18,6) NOT NULL,
    custo_unitario DECIMAL(18,6) NULL,
    PRIMARY KEY (requisicao_id, sequencia),
    CONSTRAINT fk_requisicao_item FOREIGN KEY (requisicao_id) REFERENCES requisicao_consumo (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
