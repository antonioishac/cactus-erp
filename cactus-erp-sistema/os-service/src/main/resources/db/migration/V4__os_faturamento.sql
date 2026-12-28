-- Encerramento da OS gera título a receber e baixa as peças do estoque.
ALTER TABLE os_abertura ADD COLUMN faturada TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'O encerramento gerou título a receber';

-- Peças baixadas no encerramento: o id de cada linha é o origemId (idempotente) no estoque.
CREATE TABLE os_baixa_estoque (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    os_abertura_id    BIGINT        NOT NULL,
    produto_id        BIGINT        NOT NULL,
    deposito_id       BIGINT        NOT NULL,
    quantidade        DECIMAL(18,6) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_os_baixa_estoque_abertura (os_abertura_id),
    CONSTRAINT fk_os_baixa_estoque_abertura FOREIGN KEY (os_abertura_id) REFERENCES os_abertura (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
