-- EST-09: saldo_estoque.quantidade_bloqueada = soma do pendente dos bloqueios ATIVO.
ALTER TABLE saldo_estoque ADD COLUMN quantidade_bloqueada DECIMAL(18,6) NOT NULL DEFAULT 0;

CREATE TABLE bloqueio_estoque (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    produto_id            BIGINT        NOT NULL,
    deposito_id           BIGINT        NOT NULL,
    motivo                VARCHAR(15)   NOT NULL,
    observacao            VARCHAR(200)  NULL,
    quantidade            DECIMAL(18,6) NOT NULL,
    quantidade_liberada   DECIMAL(18,6) NOT NULL DEFAULT 0,
    quantidade_descartada DECIMAL(18,6) NOT NULL DEFAULT 0,
    situacao              VARCHAR(15)   NOT NULL,
    data_criacao          DATETIME(6)   NOT NULL,
    data_atualizacao      DATETIME(6)   NOT NULL,
    criado_por            VARCHAR(100)  NULL,
    atualizado_por        VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_bloqueio_produto_deposito (produto_id, deposito_id, situacao),
    CONSTRAINT fk_bloqueio_deposito FOREIGN KEY (deposito_id) REFERENCES deposito (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
