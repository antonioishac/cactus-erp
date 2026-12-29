-- BYOK: preço por modelo (vazio até o admin preencher) e consumo mensal por modelo.
CREATE TABLE agente_preco_modelo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    empresa_id BIGINT NOT NULL,
    modelo VARCHAR(100) NOT NULL,
    preco_entrada_milhao DECIMAL(12,4) NOT NULL,
    preco_saida_milhao DECIMAL(12,4) NOT NULL,
    data_criacao DATETIME(6) NOT NULL,
    data_atualizacao DATETIME(6) NOT NULL,
    criado_por VARCHAR(100) NULL,
    atualizado_por VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_agente_preco_modelo (empresa_id, modelo)
) ENGINE = InnoDB;

CREATE TABLE agente_consumo_modelo (
    id BIGINT NOT NULL AUTO_INCREMENT,
    empresa_id BIGINT NOT NULL,
    modelo VARCHAR(100) NOT NULL,
    mes_referencia VARCHAR(7) NOT NULL,
    tokens_entrada BIGINT NOT NULL DEFAULT 0,
    tokens_saida BIGINT NOT NULL DEFAULT 0,
    data_criacao DATETIME(6) NOT NULL,
    data_atualizacao DATETIME(6) NOT NULL,
    criado_por VARCHAR(100) NULL,
    atualizado_por VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_agente_consumo_modelo (empresa_id, mes_referencia, modelo)
) ENGINE = InnoDB;
