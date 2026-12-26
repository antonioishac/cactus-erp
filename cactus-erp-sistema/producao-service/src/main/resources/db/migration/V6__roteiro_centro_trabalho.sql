CREATE TABLE centro_trabalho (
    id BIGINT NOT NULL AUTO_INCREMENT,
    empresa_id BIGINT NOT NULL,
    nome VARCHAR(100) NOT NULL,
    capacidade_horas_dia DECIMAL(9,2) NOT NULL,
    custo_hora DECIMAL(18,6) NOT NULL,
    situacao CHAR(1) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_centro_nome UNIQUE (empresa_id, nome)
) ENGINE=InnoDB;

CREATE TABLE ficha_tecnica_operacao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ficha_id BIGINT NOT NULL,
    sequencia INT NOT NULL,
    centro_id BIGINT NOT NULL,
    descricao VARCHAR(150) NOT NULL,
    tempo_preparacao_min DECIMAL(12,4) NOT NULL,
    tempo_execucao_min DECIMAL(12,4) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_ficha_operacao_ficha FOREIGN KEY (ficha_id) REFERENCES ficha_tecnica (id),
    CONSTRAINT fk_ficha_operacao_centro FOREIGN KEY (centro_id) REFERENCES centro_trabalho (id)
) ENGINE=InnoDB;

CREATE TABLE ordem_producao_operacao (
    id BIGINT NOT NULL AUTO_INCREMENT,
    ordem_id BIGINT NOT NULL,
    centro_id BIGINT NOT NULL,
    descricao VARCHAR(150) NOT NULL,
    minutos_previstos DECIMAL(18,4) NOT NULL,
    custo_hora DECIMAL(18,6) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_op_operacao_ordem FOREIGN KEY (ordem_id) REFERENCES ordem_producao (id),
    CONSTRAINT fk_op_operacao_centro FOREIGN KEY (centro_id) REFERENCES centro_trabalho (id)
) ENGINE=InnoDB;

CREATE TABLE apontamento_hora (
    id BIGINT NOT NULL AUTO_INCREMENT,
    apontamento_id BIGINT NOT NULL,
    centro_id BIGINT NOT NULL,
    minutos DECIMAL(18,4) NOT NULL,
    custo_hora DECIMAL(18,6) NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_hora_apontamento FOREIGN KEY (apontamento_id) REFERENCES apontamento (id),
    CONSTRAINT fk_hora_centro FOREIGN KEY (centro_id) REFERENCES centro_trabalho (id)
) ENGINE=InnoDB;

ALTER TABLE apontamento ADD COLUMN custo_operacao DECIMAL(18,6) NOT NULL DEFAULT 0;
