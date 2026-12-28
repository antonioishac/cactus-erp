CREATE TABLE registro_cobranca (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id        BIGINT       NOT NULL,
    conta_receber_id  BIGINT       NOT NULL,
    data_contato      DATE         NOT NULL,
    canal             VARCHAR(15)  NOT NULL COMMENT 'TELEFONE | WHATSAPP | EMAIL | PRESENCIAL | CARTA',
    observacao        VARCHAR(500) NOT NULL,
    promessa_para     DATE         NULL,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_registro_cobranca_titulo (empresa_id, conta_receber_id),
    CONSTRAINT fk_registro_cobranca_titulo FOREIGN KEY (conta_receber_id) REFERENCES conta_receber (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
