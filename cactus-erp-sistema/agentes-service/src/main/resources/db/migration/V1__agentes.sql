-- Agentes de IA: configuração por empresa, execuções (com custo em tokens) e propostas auditáveis.
-- A IA é opcional por empresa (ia_habilitada = FALSE por padrão): o plano pode ser vendido com ou sem IA.

CREATE TABLE agente_empresa (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id           BIGINT       NOT NULL,
    ia_habilitada        BOOLEAN      NOT NULL DEFAULT FALSE,
    perfil_padrao        VARCHAR(10)  NOT NULL DEFAULT 'LOCAL',
    limite_mensal_tokens BIGINT       NULL,
    data_criacao         DATETIME(6)  NOT NULL,
    data_atualizacao     DATETIME(6)  NOT NULL,
    criado_por           VARCHAR(100) NULL,
    atualizado_por       VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_agente_empresa (empresa_id)
) ENGINE = InnoDB;

CREATE TABLE agente_config (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id        BIGINT        NOT NULL,
    agente            VARCHAR(40)   NOT NULL,
    ativo             BOOLEAN       NOT NULL DEFAULT FALSE,
    politica          VARCHAR(20)   NOT NULL DEFAULT 'REVISAO',
    confianca_minima  DECIMAL(4,3)  NOT NULL DEFAULT 0.850,
    perfil_modelo     VARCHAR(10)   NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_agente_config (empresa_id, agente)
) ENGINE = InnoDB;

CREATE TABLE agente_execucao (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id        BIGINT        NOT NULL,
    agente            VARCHAR(40)   NOT NULL,
    situacao          VARCHAR(15)   NOT NULL,
    origem            VARCHAR(15)   NOT NULL,
    perfil_modelo     VARCHAR(10)   NULL,
    inicio            DATETIME(6)   NOT NULL,
    fim               DATETIME(6)   NULL,
    itens_analisados  INT           NOT NULL DEFAULT 0,
    propostas_geradas INT           NOT NULL DEFAULT 0,
    tokens_entrada    BIGINT        NOT NULL DEFAULT 0,
    tokens_saida      BIGINT        NOT NULL DEFAULT 0,
    resumo            VARCHAR(500)  NULL,
    erro              VARCHAR(500)  NULL,
    data_criacao      DATETIME(6)   NOT NULL,
    data_atualizacao  DATETIME(6)   NOT NULL,
    criado_por        VARCHAR(100)  NULL,
    atualizado_por    VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    KEY idx_execucao_empresa_inicio (empresa_id, inicio),
    KEY idx_execucao_empresa_agente (empresa_id, agente, inicio)
) ENGINE = InnoDB;

CREATE TABLE agente_proposta (
    id               BIGINT         NOT NULL AUTO_INCREMENT,
    empresa_id       BIGINT         NOT NULL,
    execucao_id      BIGINT         NULL,
    agente           VARCHAR(40)    NOT NULL,
    tipo             VARCHAR(40)    NOT NULL,
    referencia_tipo  VARCHAR(40)    NOT NULL,
    referencia_id    BIGINT         NOT NULL,
    titulo           VARCHAR(200)   NOT NULL,
    descricao        VARCHAR(1000)  NULL,
    payload          TEXT           NULL,
    evidencia        TEXT           NULL,
    confianca        DECIMAL(4,3)   NULL,
    aplicavel        BOOLEAN        NOT NULL DEFAULT TRUE,
    situacao         VARCHAR(12)    NOT NULL,
    decidido_por     VARCHAR(100)   NULL,
    decidido_em      DATETIME(6)    NULL,
    aplicado_em      DATETIME(6)    NULL,
    motivo           VARCHAR(500)   NULL,
    data_criacao     DATETIME(6)    NOT NULL,
    data_atualizacao DATETIME(6)    NOT NULL,
    criado_por       VARCHAR(100)   NULL,
    atualizado_por   VARCHAR(100)   NULL,
    PRIMARY KEY (id),
    KEY idx_proposta_empresa_situacao (empresa_id, situacao, data_criacao),
    KEY idx_proposta_empresa_agente (empresa_id, agente, situacao),
    KEY idx_proposta_referencia (empresa_id, tipo, referencia_id, situacao),
    CONSTRAINT fk_proposta_execucao FOREIGN KEY (execucao_id) REFERENCES agente_execucao (id) ON DELETE SET NULL
) ENGINE = InnoDB;

-- Arquivo gerado pelo agente (ex.: foto tratada) guardado até a decisão; só sobe para o cadastro quando aprovada.
CREATE TABLE agente_proposta_anexo (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    proposta_id      BIGINT       NOT NULL,
    content_type     VARCHAR(60)  NOT NULL,
    conteudo         MEDIUMBLOB   NOT NULL,
    data_criacao     DATETIME(6)  NOT NULL,
    data_atualizacao DATETIME(6)  NOT NULL,
    criado_por       VARCHAR(100) NULL,
    atualizado_por   VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_anexo_proposta (proposta_id),
    CONSTRAINT fk_anexo_proposta FOREIGN KEY (proposta_id) REFERENCES agente_proposta (id) ON DELETE CASCADE
) ENGINE = InnoDB;
