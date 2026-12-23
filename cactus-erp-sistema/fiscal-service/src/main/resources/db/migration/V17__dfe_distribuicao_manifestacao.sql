-- Distribuição DF-e (NFeDistribuicaoDFe) e manifestação do destinatário (A3-07). Uso autorizado somente em homologação
-- enquanto o certificado A3 de teste estiver em uso (ver TravaSomenteHomologacao).

-- Controle do último NSU por empresa+ambiente. proxima_consulta_apos é o intervalo mínimo que a SEFAZ exige (1h após
-- 137/656): nenhuma consulta nova é feita antes dele.
CREATE TABLE dfe_controle_nsu (
    id                      BIGINT      NOT NULL AUTO_INCREMENT,
    empresa_id              BIGINT      NOT NULL,
    ambiente                VARCHAR(12) NOT NULL COMMENT 'PRODUCAO | HOMOLOGACAO',
    ultimo_nsu              VARCHAR(15) NOT NULL DEFAULT '000000000000000',
    maximo_nsu              VARCHAR(15) NULL,
    ultimo_codigo_status    VARCHAR(3)  NULL,
    ultimo_motivo           VARCHAR(255) NULL,
    ultima_consulta         DATETIME(6) NULL,
    proxima_consulta_apos   DATETIME(6) NULL,
    agendamento_ativo       BOOLEAN     NOT NULL DEFAULT FALSE COMMENT 'empresa participa do job agendado (que também precisa estar habilitado)',
    data_criacao            DATETIME(6) NOT NULL,
    data_atualizacao        DATETIME(6) NOT NULL,
    criado_por              VARCHAR(100) NULL,
    atualizado_por          VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dfe_controle_empresa_ambiente (empresa_id, ambiente)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- NF-e recebida (resNFe resumo ou procNFe completo). Uma linha por chave: o procNFe promove o resumo.
CREATE TABLE dfe_documento_recebido (
    id                       BIGINT        NOT NULL AUTO_INCREMENT,
    empresa_id               BIGINT        NOT NULL,
    ambiente                 VARCHAR(12)   NOT NULL,
    chave_acesso             CHAR(44)      NOT NULL,
    nsu                      VARCHAR(15)   NOT NULL,
    tipo_conteudo            VARCHAR(10)   NOT NULL COMMENT 'RESUMO | COMPLETO',
    cnpj_emitente            VARCHAR(14)   NULL,
    nome_emitente            VARCHAR(100)  NULL,
    inscricao_estadual       VARCHAR(20)   NULL,
    data_emissao             DATETIME(6)   NULL,
    valor_total              DECIMAL(15,2) NULL,
    situacao_nfe             VARCHAR(10)   NULL COMMENT 'AUTORIZADA | DENEGADA | CANCELADA (cSitNFe)',
    protocolo                VARCHAR(20)   NULL,
    situacao_manifestacao    VARCHAR(15)   NOT NULL DEFAULT 'NAO_MANIFESTADA' COMMENT 'NAO_MANIFESTADA | CIENCIA | CONFIRMADA | DESCONHECIDA | NAO_REALIZADA',
    xml                      MEDIUMTEXT    NULL,
    data_criacao             DATETIME(6)   NOT NULL,
    data_atualizacao         DATETIME(6)   NOT NULL,
    criado_por               VARCHAR(100)  NULL,
    atualizado_por           VARCHAR(100)  NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dfe_documento_chave (empresa_id, ambiente, chave_acesso),
    KEY idx_dfe_documento_lista (empresa_id, ambiente, situacao_manifestacao, data_emissao)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Evento de NF-e recebido (resEvento / procEventoNFe). Idempotente por NSU.
CREATE TABLE dfe_evento_recebido (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    empresa_id        BIGINT       NOT NULL,
    ambiente          VARCHAR(12)  NOT NULL,
    nsu               VARCHAR(15)  NOT NULL,
    chave_acesso      CHAR(44)     NOT NULL,
    tipo_evento       VARCHAR(6)   NOT NULL,
    sequencia         SMALLINT     NOT NULL,
    descricao         VARCHAR(100) NULL,
    data_evento       DATETIME(6)  NULL,
    protocolo         VARCHAR(20)  NULL,
    xml               TEXT         NULL,
    data_criacao      DATETIME(6)  NOT NULL,
    data_atualizacao  DATETIME(6)  NOT NULL,
    criado_por        VARCHAR(100) NULL,
    atualizado_por    VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dfe_evento_nsu (empresa_id, ambiente, nsu),
    KEY idx_dfe_evento_chave (empresa_id, ambiente, chave_acesso)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- Manifestação do destinatário. Toda tentativa processada fica registrada; a idempotência (chave + tipo) vem do índice
-- único sobre registrada, que só vale para REGISTRADA (NULL nas rejeitadas, que podem repetir).
CREATE TABLE dfe_manifestacao (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    documento_id          BIGINT       NOT NULL,
    empresa_id            BIGINT       NOT NULL,
    ambiente              VARCHAR(12)  NOT NULL,
    chave_acesso          CHAR(44)     NOT NULL,
    tipo_evento           VARCHAR(15)  NOT NULL COMMENT 'CIENCIA 210210 | CONFIRMACAO 210200 | DESCONHECIMENTO 210220 | NAO_REALIZADA 210240',
    justificativa         VARCHAR(255) NULL,
    situacao              VARCHAR(10)  NOT NULL COMMENT 'REGISTRADA | REJEITADA',
    registrada            SMALLINT     NULL COMMENT '1 quando REGISTRADA, NULL caso contrário',
    protocolo             VARCHAR(20)  NULL,
    codigo_status_sefaz   VARCHAR(3)   NULL,
    mensagem_sefaz        VARCHAR(500) NULL,
    data_registro         DATETIME(6)  NULL,
    xml_evento            TEXT         NULL,
    data_criacao          DATETIME(6)  NOT NULL,
    data_atualizacao      DATETIME(6)  NOT NULL,
    criado_por            VARCHAR(100) NULL,
    atualizado_por        VARCHAR(100) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dfe_manifestacao_registrada (empresa_id, ambiente, chave_acesso, tipo_evento, registrada),
    KEY idx_dfe_manifestacao_documento (documento_id),
    CONSTRAINT fk_dfe_manifestacao_documento FOREIGN KEY (documento_id) REFERENCES dfe_documento_recebido (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
