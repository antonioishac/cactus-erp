-- Ficha técnica (BOM). Produto é do cadastro-base (referência sem FK, outro schema).
CREATE TABLE ficha_tecnica (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id             BIGINT        NOT NULL,
    produto_id             BIGINT        NOT NULL,
    versao                 INT           NOT NULL,
    descricao              VARCHAR(150)  NOT NULL,
    tipo                   VARCHAR(20)   NOT NULL,
    rendimento             DECIMAL(18,6) NOT NULL,
    unidade                VARCHAR(10)   NOT NULL,
    vigencia_inicio        DATE          NOT NULL,
    vigencia_fim           DATE          NULL,
    observacao             VARCHAR(1000) NULL,
    situacao               CHAR(1)       NOT NULL,
    data_criacao           DATETIME(6)   NOT NULL,
    data_atualizacao       DATETIME(6)   NOT NULL,
    criado_por             VARCHAR(100)  NULL,
    atualizado_por         VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_ficha_versao UNIQUE (empresa_id, produto_id, versao),
    INDEX idx_ficha_empresa_situacao (empresa_id, situacao)
) ENGINE=InnoDB;

CREATE TABLE ficha_tecnica_item (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    ficha_id          BIGINT        NOT NULL,
    sequencia         INT           NOT NULL,
    produto_id        BIGINT        NOT NULL,
    quantidade        DECIMAL(18,6) NOT NULL,
    unidade           VARCHAR(10)   NOT NULL,
    fator_conversao   DECIMAL(18,9) NOT NULL,
    perda_percentual  DECIMAL(7,4)  NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_ficha_item_ficha FOREIGN KEY (ficha_id) REFERENCES ficha_tecnica (id),
    INDEX idx_ficha_item_produto (produto_id)
) ENGINE=InnoDB;
