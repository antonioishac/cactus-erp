-- EST-17: estoque em poder de terceiros (ENVIADA) e de terceiros em nosso poder (RECEBIDA).
CREATE TABLE consignacao (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    tipo                 VARCHAR(10)   NOT NULL,
    produto_id           BIGINT        NOT NULL,
    deposito_id          BIGINT        NOT NULL,
    parceiro_nome        VARCHAR(150)  NOT NULL,
    quantidade           DECIMAL(18,6) NOT NULL,
    quantidade_devolvida DECIMAL(18,6) NOT NULL DEFAULT 0,
    quantidade_acertada  DECIMAL(18,6) NOT NULL DEFAULT 0,
    valor_unitario       DECIMAL(18,6) NULL,
    observacao           VARCHAR(200)  NULL,
    situacao             VARCHAR(15)   NOT NULL,
    data_criacao         DATETIME(6)   NOT NULL,
    data_atualizacao     DATETIME(6)   NOT NULL,
    criado_por           VARCHAR(100)  NULL,
    atualizado_por       VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_consignacao_deposito (deposito_id, tipo, situacao),
    CONSTRAINT fk_consignacao_deposito FOREIGN KEY (deposito_id) REFERENCES deposito (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
