CREATE TABLE ordem_producao (
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id             BIGINT        NOT NULL,
    ficha_id               BIGINT        NOT NULL,
    produto_id             BIGINT        NOT NULL,
    deposito_insumo_id     BIGINT        NOT NULL,
    deposito_acabado_id    BIGINT        NOT NULL,
    quantidade_planejada   DECIMAL(18,6) NOT NULL,
    quantidade_produzida   DECIMAL(18,6) NOT NULL,
    quantidade_refugo      DECIMAL(18,6) NOT NULL,
    custo_previsto_unitario DECIMAL(18,6) NULL,
    situacao               VARCHAR(15)   NOT NULL,
    origem                 VARCHAR(20)   NOT NULL,
    origem_id              BIGINT        NULL,
    data_prevista          DATE          NULL,
    observacao             VARCHAR(1000) NULL,
    data_criacao           DATETIME(6)   NOT NULL,
    data_atualizacao       DATETIME(6)   NOT NULL,
    criado_por             VARCHAR(100)  NULL,
    atualizado_por         VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    INDEX idx_op_empresa_situacao (empresa_id, situacao),
    INDEX idx_op_produto (empresa_id, produto_id)
) ENGINE=InnoDB;

CREATE TABLE ordem_producao_material (
    id                    BIGINT        NOT NULL AUTO_INCREMENT,
    ordem_id              BIGINT        NOT NULL,
    produto_id            BIGINT        NOT NULL,
    quantidade_prevista   DECIMAL(18,6) NOT NULL,
    data_criacao          DATETIME(6)   NOT NULL,
    data_atualizacao      DATETIME(6)   NOT NULL,
    criado_por            VARCHAR(100)  NULL,
    atualizado_por        VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_op_material_ordem FOREIGN KEY (ordem_id) REFERENCES ordem_producao (id),
    CONSTRAINT uk_op_material UNIQUE (ordem_id, produto_id),
    INDEX idx_op_material_produto (produto_id)
) ENGINE=InnoDB;

CREATE TABLE apontamento (
    id                  BIGINT        NOT NULL AUTO_INCREMENT,
    ordem_id            BIGINT        NOT NULL,
    chave               VARCHAR(64)   NOT NULL,
    quantidade_boa      DECIMAL(18,6) NOT NULL,
    quantidade_refugo   DECIMAL(18,6) NOT NULL,
    motivo_refugo       VARCHAR(250)  NULL,
    custo_material      DECIMAL(18,6) NOT NULL,
    custo_completo      BIT           NOT NULL,
    situacao            VARCHAR(15)   NOT NULL,
    mensagem            VARCHAR(500)  NULL,
    movimento_entrada_id BIGINT       NULL,
    data_criacao        DATETIME(6)   NOT NULL,
    data_atualizacao    DATETIME(6)   NOT NULL,
    criado_por          VARCHAR(100)  NULL,
    atualizado_por      VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_apontamento_ordem FOREIGN KEY (ordem_id) REFERENCES ordem_producao (id),
    CONSTRAINT uk_apontamento_chave UNIQUE (ordem_id, chave)
) ENGINE=InnoDB;

CREATE TABLE apontamento_consumo (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    apontamento_id    BIGINT        NOT NULL,
    produto_id        BIGINT        NOT NULL,
    quantidade        DECIMAL(18,6) NOT NULL,
    custo_unitario    DECIMAL(18,6) NULL,
    movimento_id      BIGINT        NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_consumo_apontamento FOREIGN KEY (apontamento_id) REFERENCES apontamento (id)
) ENGINE=InnoDB;
