-- Imagens do produto. O arquivo fica em disco (cactus.loja.imagens.base-path); a tabela guarda a chave.
CREATE TABLE produto_loja_imagem (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    produto_loja_id   BIGINT       NOT NULL,
    chave             VARCHAR(100) NOT NULL,
    content_type      VARCHAR(30)  NOT NULL,
    ordem             INT          NOT NULL DEFAULT 0 COMMENT 'Menor = principal',
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    KEY idx_imagem_produto (produto_loja_id, ordem),
    CONSTRAINT fk_imagem_produto FOREIGN KEY (produto_loja_id) REFERENCES produto_loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
