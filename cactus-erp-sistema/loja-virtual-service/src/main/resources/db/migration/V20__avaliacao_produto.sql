-- Avaliação feita por quem recebeu o pedido: uma por comprador e produto; a loja pode ocultar ou responder.
CREATE TABLE avaliacao_produto (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    loja_id          BIGINT       NOT NULL,
    produto_loja_id  BIGINT       NOT NULL,
    cliente_loja_id  BIGINT       NOT NULL,
    pedido_id        BIGINT       NOT NULL,
    nota             INT          NOT NULL,
    comentario       VARCHAR(500) NULL,
    oculta           TINYINT(1)   NOT NULL DEFAULT 0,
    resposta         VARCHAR(500) NULL,
    data_criacao     DATETIME(6)  NOT NULL,
    data_atualizacao DATETIME(6)  NOT NULL,
    criado_por       VARCHAR(100) NULL,
    atualizado_por   VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_avaliacao_cliente_produto (cliente_loja_id, produto_loja_id),
    KEY idx_avaliacao_produto (produto_loja_id, oculta, id),
    KEY idx_avaliacao_loja (loja_id, id),
    CONSTRAINT ck_avaliacao_nota CHECK (nota BETWEEN 1 AND 5),
    CONSTRAINT fk_avaliacao_produto FOREIGN KEY (produto_loja_id) REFERENCES produto_loja (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
