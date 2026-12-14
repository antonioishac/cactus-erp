-- Acesso do comprador sem senha. LINK: enviado por e-mail, curto e de uso único. SESSAO: criada ao usar o link.
-- Só o hash do token é guardado.
CREATE TABLE acesso_cliente (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    cliente_loja_id   BIGINT       NOT NULL,
    tipo              VARCHAR(8)   NOT NULL COMMENT 'LINK | SESSAO',
    token_hash        CHAR(64)     NOT NULL,
    expira_em         DATETIME(6)  NOT NULL,
    encerrado_em      DATETIME(6)  NULL COMMENT 'Link usado ou sessão encerrada',
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_acesso_token (token_hash),
    KEY idx_acesso_cliente (cliente_loja_id, tipo, expira_em),
    KEY idx_acesso_expira (expira_em),
    CONSTRAINT fk_acesso_cliente FOREIGN KEY (cliente_loja_id) REFERENCES cliente_loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
