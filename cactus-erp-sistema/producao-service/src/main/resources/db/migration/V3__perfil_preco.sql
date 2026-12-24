CREATE TABLE perfil_preco (
    id                      BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id              BIGINT        NOT NULL,
    nome                    VARCHAR(100)  NOT NULL,
    impostos_percentual     DECIMAL(7,4)  NOT NULL,
    taxas_percentual        DECIMAL(7,4)  NOT NULL,
    despesas_percentual     DECIMAL(7,4)  NOT NULL,
    lucro_percentual        DECIMAL(7,4)  NOT NULL,
    situacao                CHAR(1)       NOT NULL,
    data_criacao            DATETIME(6)   NOT NULL,
    data_atualizacao        DATETIME(6)   NOT NULL,
    criado_por              VARCHAR(100)  NULL,
    atualizado_por          VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_perfil_preco_nome UNIQUE (empresa_id, nome)
) ENGINE=InnoDB;
