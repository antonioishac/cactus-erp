-- Codigos de barras/embalagens adicionais do produto. O principal continua em produto.gtin (fator 1).
CREATE TABLE produto_codigo_barras (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    produto_id        BIGINT        NOT NULL,
    codigo            VARCHAR(14)   NOT NULL,
    fator             DECIMAL(18,6) NOT NULL COMMENT 'quantidade na unidade de estoque',
    descricao         VARCHAR(60)   NULL COMMENT 'ex.: Caixa com 12',
    data_criacao      TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    data_atualizacao  TIMESTAMP(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_produto_codigo_barras (codigo),
    KEY idx_produto_codigo_barras_produto (produto_id),
    CONSTRAINT fk_produto_codigo_barras_produto FOREIGN KEY (produto_id) REFERENCES produto (id)
);
