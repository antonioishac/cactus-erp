-- Assunto/texto de e-mail por evento, editável pela loja; NULL = texto padrão.
CREATE TABLE loja_email_modelo (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    loja_id           BIGINT        NOT NULL,
    evento            VARCHAR(40)   NOT NULL,
    assunto           VARCHAR(150)  NULL,
    texto             VARCHAR(2000) NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_loja_email_modelo (loja_id, evento)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
