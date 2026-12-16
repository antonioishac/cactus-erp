-- Histórico de alertas do celular: um registro por (empresa, tipo, chave) enquanto o alerta existe;
-- some da lista ativa quando o cliente deixa de vê-lo (resolvido_em) e volta a abrir se reaparecer.
CREATE TABLE alerta_historico (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id          BIGINT       NOT NULL,
    tipo                VARCHAR(60)  NOT NULL,
    chave               VARCHAR(120) NOT NULL,
    titulo              VARCHAR(200) NOT NULL,
    detalhe             VARCHAR(500) NULL,
    grave               BOOLEAN      NOT NULL DEFAULT FALSE,
    primeira_ocorrencia DATETIME(6)  NOT NULL,
    ultima_ocorrencia   DATETIME(6)  NOT NULL,
    resolvido_em        DATETIME(6)  NULL,
    data_criacao        DATETIME(6)  NOT NULL,
    data_atualizacao    DATETIME(6)  NOT NULL,
    criado_por          VARCHAR(100) NULL,
    atualizado_por      VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_alerta_empresa_tipo_chave (empresa_id, tipo, chave),
    KEY idx_alerta_empresa_ultima (empresa_id, ultima_ocorrencia),
    KEY idx_alerta_ultima (ultima_ocorrencia)
) ENGINE = InnoDB;

CREATE TABLE alerta_leitura (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    alerta_id        BIGINT       NOT NULL,
    usuario_id       BIGINT       NOT NULL,
    lido_em          DATETIME(6)  NOT NULL,
    data_criacao     DATETIME(6)  NOT NULL,
    data_atualizacao DATETIME(6)  NOT NULL,
    criado_por       VARCHAR(100) NULL,
    atualizado_por   VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_leitura_alerta_usuario (alerta_id, usuario_id),
    CONSTRAINT fk_leitura_alerta FOREIGN KEY (alerta_id) REFERENCES alerta_historico (id) ON DELETE CASCADE
) ENGINE = InnoDB;
