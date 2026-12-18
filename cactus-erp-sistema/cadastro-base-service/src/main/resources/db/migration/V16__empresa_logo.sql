-- Logo da empresa para os relatórios (PDF/Excel). Sem registro = relatório sai com a marca Cactus.
CREATE TABLE empresa_logo (
    empresa_id    BIGINT       NOT NULL,
    content_type  VARCHAR(30)  NOT NULL,
    conteudo      MEDIUMBLOB   NOT NULL,
    atualizado_em DATETIME(6)  NOT NULL,
    PRIMARY KEY (empresa_id),
    CONSTRAINT fk_empresa_logo_empresa FOREIGN KEY (empresa_id) REFERENCES empresa (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
