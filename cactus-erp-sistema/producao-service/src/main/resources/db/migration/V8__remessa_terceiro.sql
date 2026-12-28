CREATE TABLE remessa_terceiro (
    id BIGINT NOT NULL AUTO_INCREMENT,
    empresa_id BIGINT NOT NULL,
    terceiro VARCHAR(150) NOT NULL,
    produto_id BIGINT NOT NULL,
    produto_nome VARCHAR(200) NOT NULL,
    unidade VARCHAR(10) NULL,
    quantidade DECIMAL(18,6) NOT NULL,
    quantidade_retornada DECIMAL(18,6) NOT NULL,
    data_remessa DATE NOT NULL,
    prazo_retorno DATE NULL,
    documento VARCHAR(60) NULL,
    pendente BOOLEAN NOT NULL,
    versao BIGINT NOT NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    INDEX idx_remessa_empresa (empresa_id, pendente, data_remessa)
) ENGINE=InnoDB;

CREATE TABLE remessa_terceiro_retorno (
    remessa_id BIGINT NOT NULL,
    data_retorno DATE NOT NULL,
    quantidade DECIMAL(18,6) NOT NULL,
    documento VARCHAR(60) NULL,
    INDEX idx_retorno_remessa (remessa_id),
    CONSTRAINT fk_retorno_remessa FOREIGN KEY (remessa_id) REFERENCES remessa_terceiro (id) ON DELETE CASCADE
) ENGINE=InnoDB;
