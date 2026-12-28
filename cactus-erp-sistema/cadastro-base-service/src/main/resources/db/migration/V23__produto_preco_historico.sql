CREATE TABLE produto_preco_historico (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    produto_id       BIGINT        NOT NULL,
    preco_anterior   DECIMAL(18,6) NULL,
    preco_novo       DECIMAL(18,6) NULL,
    origem           VARCHAR(20)   NOT NULL,
    data_criacao     DATETIME(6)   NOT NULL,
    data_atualizacao DATETIME(6)   NOT NULL,
    criado_por       VARCHAR(100)  NULL,
    atualizado_por   VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY ix_preco_historico_produto (produto_id, data_criacao),
    CONSTRAINT fk_preco_historico_produto FOREIGN KEY (produto_id) REFERENCES produto (id) ON DELETE CASCADE
) ENGINE=InnoDB;
